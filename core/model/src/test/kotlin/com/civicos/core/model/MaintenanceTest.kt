package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MaintenanceTest {
    private val zone = ZoneId.of("America/Mexico_City")
    private fun ms(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun oil(dateMs: Long, km: Double?) =
        MaintenanceRecord(item = MaintenanceItem.OIL, dateMs = dateMs, odometerKm = km)

    @Test
    fun neverDone_isUnknown() {
        val s = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, MaintenanceItem.OIL.defaultInterval, null, 120_000.0, ms(2026, 12, 1), zone = zone)
        assertEquals(MaintenanceLevel.UNKNOWN, s.level)
        assertEquals("Sin registro", s.remainingText())
    }

    @Test
    fun oil_okThenSoonThenDue_byKm() {
        val interval = MaintenanceInterval(7_500, null)
        val last = oil(ms(2026, 11, 1), 100_000.0)
        val now = ms(2026, 11, 20)
        assertEquals(MaintenanceLevel.OK, MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, 103_000.0, now, zone = zone).level)
        val soon = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, 107_200.0, now, zone = zone)
        assertEquals(MaintenanceLevel.SOON, soon.level)
        assertEquals(300.0, soon.remainingKm!!, 0.001)
        assertEquals("Cambio de aceite en 300 km", soon.reminderText())
        val due = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, 107_700.0, now, zone = zone)
        assertEquals(MaintenanceLevel.DUE, due.level)
        assertEquals("pasado por 200 km", due.remainingText())
    }

    @Test
    fun overdue_showsOnlyTheOverdueCriterion() {
        val last = oil(ms(2026, 11, 1), 100_000.0)
        val s = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, MaintenanceInterval(5_000, 6), last, 107_000.0, ms(2026, 11, 2), zone = zone)
        assertEquals("pasado por 2,000 km", s.remainingText())
    }

    @Test
    fun byDate_usesCalendarMonths() {
        val interval = MaintenanceInterval(null, 6)
        val last = oil(ms(2026, 6, 1), null)
        val s = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, null, ms(2026, 11, 21), zone = zone)
        assertEquals(10L, s.remainingDays)
        assertEquals(MaintenanceLevel.SOON, s.level)
        val late = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, null, ms(2026, 12, 3), zone = zone)
        assertEquals(MaintenanceLevel.DUE, late.level)
        assertEquals("vencido hace 2 días", late.remainingText())
    }

    @Test
    fun noOdometer_kmCriterionSkipped_dateStillWorks() {
        val last = oil(ms(2026, 11, 1), 100_000.0)
        val s = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, MaintenanceInterval(7_500, 6), last, null, ms(2026, 11, 2), zone = zone)
        assertNull(s.remainingKm)
        assertNotNull(s.remainingDays)
        assertEquals(MaintenanceLevel.OK, s.level)
    }

    @Test
    fun severeUse_shortensOnlyOil() {
        val interval = MaintenanceInterval(8_000, null)
        val last = oil(ms(2026, 11, 1), 100_000.0)
        val s = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, interval, last, 105_000.0, ms(2026, 11, 2), severeReason = "x", zone = zone)
        assertEquals(1_000.0, s.remainingKm!!, 0.001) // 8000 * 0.75 = 6000
        assertEquals("x", s.severeReason)
        val air = MaintenanceEvaluator.evaluate(
            MaintenanceItem.TUNE_UP, interval, last.copy(item = MaintenanceItem.TUNE_UP), 105_000.0, ms(2026, 11, 2),
            severeReason = "x", zone = zone,
        )
        assertEquals(3_000.0, air.remainingKm!!, 0.001)
        assertNull(air.severeReason)
    }

    @Test
    fun severeDetector() {
        assertNull(SevereUseDetector.reason(listOf(2.0, 3.0, 4.0), 0.0)) // pocos viajes
        assertNull(SevereUseDetector.reason(listOf(2.0, 30.0, 40.0, 50.0, 60.0), 5.0))
        assertTrue(SevereUseDetector.reason(listOf(2.0, 3.0, 4.0, 50.0, 6.0), 0.0)!!.contains("4 de 5"))
        assertTrue(SevereUseDetector.reason(emptyList(), 12.0)!!.contains("12 min"))
    }

    @Test
    fun nextService_picksMostUrgent() {
        val now = ms(2026, 11, 20)
        val oilSoon = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, MaintenanceInterval(7_500, null), oil(now, 100_000.0), 107_200.0, now, zone = zone)
        val airOk = MaintenanceEvaluator.evaluate(
            MaintenanceItem.TUNE_UP, MaintenanceInterval(20_000, null),
            oil(now, 100_000.0).copy(item = MaintenanceItem.TUNE_UP), 107_200.0, now, zone = zone,
        )
        val unknown = MaintenanceEvaluator.evaluate(MaintenanceItem.BRAKES_TIRES, MaintenanceInterval(100_000, null), null, 107_200.0, now, zone = zone)
        assertEquals(MaintenanceItem.OIL, MaintenanceEvaluator.nextService(listOf(airOk, unknown, oilSoon))?.item)
        // Al arrancar sólo se avisa lo que ya toca.
        assertTrue(MaintenanceEvaluator.reminders(listOf(airOk, unknown, oilSoon)).isEmpty())
        val oilDue = MaintenanceEvaluator.evaluate(MaintenanceItem.OIL, MaintenanceInterval(7_500, null), oil(now, 100_000.0), 107_600.0, now, zone = zone)
        assertEquals(listOf(MaintenanceItem.OIL), MaintenanceEvaluator.reminders(listOf(airOk, unknown, oilDue)).map { it.item })
    }

    @Test
    fun odometer_countsTripsWithoutDoubleCountingActiveTrip() {
        assertNull(OdometerCalculator.current(null, 10.0, 1.0, 0.0))
        // Se capturó 120,000 con 3 km ya recorridos en el viaje en curso.
        assertEquals(120_002.0, OdometerCalculator.current(120_000.0, 0.0, 5.0, 3.0)!!, 0.001)
        // El viaje terminó con 5 km y se guardó.
        assertEquals(120_002.0, OdometerCalculator.current(120_000.0, 5.0, 0.0, 3.0)!!, 0.001)
    }

    @Test
    fun counterOdometer_addsKmDrivenWithTheAppOff() {
        val o = CounterOdometer(anchorKm = 150_000.0, anchorCounter = 142).onReading(200)
        assertEquals(150_058.0, o.km, 0.0)
        assertEquals(false, o.needsConfirmation)
    }

    @Test
    fun counterOdometer_resetKeepsLastKmAndAsksAgain() {
        val o = CounterOdometer(150_000.0, 142).onReading(160).onReading(3)
        assertEquals(150_021.0, o.km, 0.0)
        assertEquals(true, o.needsConfirmation)
        // Sigue contando después del reinicio.
        assertEquals(150_028.0, o.onReading(10).km, 0.0)
        assertEquals(true, o.onReading(10).needsConfirmation)
    }

    @Test
    fun counterOdometer_saturatedOrHugeJumpAsksAgain() {
        val full = CounterOdometer(150_000.0, 142).onReading(65_535)
        assertEquals(150_000.0, full.km, 0.0)
        assertEquals(true, full.needsConfirmation)
        assertEquals(true, CounterOdometer(150_000.0, 142).onReading(9_000).needsConfirmation)
    }
}
