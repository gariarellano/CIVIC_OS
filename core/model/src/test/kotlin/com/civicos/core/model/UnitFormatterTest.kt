package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitFormatterTest {
    @Test
    fun `null values are shown as N-D`() {
        assertEquals("N/D", UnitFormatter.speed(null, SpeedUnit.KMH))
        assertEquals("N/D", UnitFormatter.temperature(null, TemperatureUnit.CELSIUS))
        assertEquals("N/D", UnitFormatter.voltage(null))
        assertEquals("N/D", UnitFormatter.pressure(null, PressureUnit.PSI))
    }

    @Test
    fun `conversions`() {
        assertEquals("62", UnitFormatter.speed(100.0, SpeedUnit.MPH))
        assertEquals("194°F", UnitFormatter.temperature(90.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("221", UnitFormatter.pressure(32.0, PressureUnit.KPA))
        assertEquals("14.2 V", UnitFormatter.voltage(14.2))
    }

    @Test
    fun `range estimation`() {
        assertEquals(338.0, RangeEstimator.estimateRangeKm(50.0)!!, 1.0)
        assertNull(RangeEstimator.estimateRangeKm(null))
    }
}
