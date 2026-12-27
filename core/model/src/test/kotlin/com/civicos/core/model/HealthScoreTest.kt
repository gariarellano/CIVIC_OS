package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthScoreTest {
    @Test
    fun `an airbag code lowers the score without turning on check engine`() {
        val live = VehicleSnapshot(source = DataSourceType.OBD_BLUETOOTH, checkEngineOn = false)
        val s = HealthScore.evaluate(live, emptySet(), ChargingAssessment.CHARGING_NORMAL, null, airbagCodes = 1)
        assertEquals(85, s.value)
        assertEquals(listOf("Código guardado en las bolsas de aire"), s.reasons)
    }

    private val live = VehicleSnapshot(source = DataSourceType.SIMULATOR)

    @Test
    fun `sin fuente de datos no hay puntaje`() {
        val s = HealthScore.evaluate(VehicleSnapshot.EMPTY, emptySet(), ChargingAssessment.NO_DATA, null)
        assertNull(s.value)
        assertEquals("Sin datos", s.label)
    }

    @Test
    fun `todo en orden da 100`() {
        val s = HealthScore.evaluate(live, emptySet(), ChargingAssessment.CHARGING_NORMAL, MaintenanceLevel.OK)
        assertEquals(100, s.value)
        assertEquals(Severity.OK, s.level)
        assertTrue(s.reasons.isEmpty())
    }

    @Test
    fun `carga variable de Honda no baja el puntaje`() {
        val s = HealthScore.evaluate(live, emptySet(), ChargingAssessment.CHARGING_VARIABLE_LOW, null)
        assertEquals(100, s.value)
    }

    @Test
    fun `codigos y sobrecalentamiento bajan el puntaje`() {
        val s = HealthScore.evaluate(
            live.copy(reportedDtcCount = 2),
            setOf(VehicleWarning.CHECK_ENGINE, VehicleWarning.OVERHEATING),
            ChargingAssessment.CHARGING_NORMAL,
            MaintenanceLevel.SOON,
        )
        assertEquals(100 - 24 - 30 - 5, s.value)
        assertEquals(Severity.DANGER, s.level)
        assertEquals("2 código(s) de falla", s.reasons.first())
    }

    @Test
    fun `nunca baja de cero`() {
        val s = HealthScore.evaluate(
            live.copy(reportedDtcCount = 9),
            VehicleWarning.entries.toSet(),
            ChargingAssessment.NOT_CHARGING,
            MaintenanceLevel.DUE,
        )
        assertEquals(0, s.value)
    }
}
