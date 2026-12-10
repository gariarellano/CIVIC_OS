package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TripTrackerTest {
    private fun snap(t: Long, speed: Double?, running: Boolean?, fuelLph: Double? = 6.0, source: DataSourceType = DataSourceType.OBD_BLUETOOTH) =
        VehicleSnapshot(source = source, timestampMs = t, speedKmh = speed, engineRunning = running, fuelRateLitersPerHour = fuelLph)

    @Test
    fun `integra distancia y combustible a velocidad constante`() {
        val tracker = TripTracker()
        // 60 km/h durante 10 minutos con muestras cada segundo = 10 km, 1 L a 6 L/h.
        for (i in 0..600) tracker.onSnapshot(snap(1_000L + i * 1_000L, 60.0, true))
        val trip = tracker.current!!
        assertEquals(10.0, trip.distanceKm, 0.01)
        assertEquals(1.0, trip.fuelLiters!!, 0.01)
        assertEquals(10.0, trip.averageKmPerLiter!!, 0.05)
        assertEquals(60.0, trip.averageSpeedKmh!!, 0.1)
    }

    @Test
    fun `no integra durante un corte de datos`() {
        val tracker = TripTracker(maxGapMs = 5_000)
        tracker.onSnapshot(snap(1_000, 100.0, true))
        tracker.onSnapshot(snap(2_000, 100.0, true))
        // Corte de 60 s: no se debe sumar distancia por ese hueco.
        tracker.onSnapshot(snap(62_000, 100.0, true))
        assertEquals(100.0 / 3600.0, tracker.current!!.distanceKm, 1e-6)
    }

    @Test
    fun `cierra el viaje con el motor apagado y descarta los muy cortos`() {
        val tracker = TripTracker(engineOffEndMs = 30_000)
        tracker.onSnapshot(snap(0, 0.0, true))
        tracker.onSnapshot(snap(5_000, 0.0, true))
        var finished: TripStats? = null
        for (t in 6_000L..40_000L step 1_000L) finished = tracker.onSnapshot(snap(t, 0.0, false)) ?: finished
        // 5 s de ralentí: demasiado corto para guardarse, pero ya no hay viaje activo.
        assertNull(finished)
        assertNull(tracker.current)
    }

    @Test
    fun `viaje largo se guarda al apagar el motor`() {
        val tracker = TripTracker()
        for (i in 0..120) tracker.onSnapshot(snap(1_000L + i * 1_000L, 30.0, true))
        var finished: TripStats? = null
        for (i in 121..160) finished = tracker.onSnapshot(snap(1_000L + i * 1_000L, 0.0, false)) ?: finished
        assertNotNull(finished)
        assertEquals(120_000L, finished!!.durationMs)
        assertEquals(1.0, finished.distanceKm, 0.01)
    }

    @Test
    fun `sin datos de MAF el combustible queda como no disponible`() {
        val tracker = TripTracker()
        for (i in 0..100) tracker.onSnapshot(snap(i * 1_000L, 50.0, true, fuelLph = null))
        assertNull(tracker.current!!.fuelLiters)
        assertNull(tracker.current!!.averageKmPerLiter)
    }

    @Test
    fun `cierra por falta de datos`() {
        val tracker = TripTracker(noDataEndMs = 120_000)
        for (i in 0..90) tracker.onSnapshot(snap(i * 1_000L, 40.0, true))
        assertNull(tracker.onTick(100_000))
        assertNotNull(tracker.onTick(300_000))
        assertNull(tracker.current)
    }

    @Test
    fun `consumo instantaneo es nulo en ralenti`() {
        assertNull(FuelEconomy.instantKmPerLiter(0.0, 0.8))
        assertEquals(12.5, FuelEconomy.instantKmPerLiter(100.0, 8.0)!!, 1e-9)
        assertEquals(FuelEconomy.MAX_DISPLAY_KM_PER_L, FuelEconomy.instantKmPerLiter(80.0, 0.06)!!, 1e-9)
        assertNull(FuelEconomy.instantKmPerLiter(null, 5.0))
    }
}
