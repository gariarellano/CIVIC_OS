package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryHealthEvaluatorTest {
    @Test
    fun `12_5 V with engine running is variable charging, not a fault`() {
        assertEquals(
            ChargingAssessment.CHARGING_VARIABLE_LOW,
            BatteryHealthEvaluator.assess(12.5, engineRunning = true),
        )
    }

    @Test
    fun `14_2 V with engine running is normal charging`() {
        assertEquals(ChargingAssessment.CHARGING_NORMAL, BatteryHealthEvaluator.assess(14.2, true))
    }

    @Test
    fun `11_8 V with engine running is not charging`() {
        assertEquals(ChargingAssessment.NOT_CHARGING, BatteryHealthEvaluator.assess(11.8, true))
    }

    @Test
    fun `resting voltages are classified`() {
        assertEquals(ChargingAssessment.NORMAL_RESTING, BatteryHealthEvaluator.assess(12.6, false))
        assertEquals(ChargingAssessment.LOW_RESTING, BatteryHealthEvaluator.assess(12.2, false))
        assertEquals(ChargingAssessment.DISCHARGED, BatteryHealthEvaluator.assess(11.7, false))
    }

    @Test
    fun `overvoltage and missing data`() {
        assertEquals(ChargingAssessment.OVERCHARGING, BatteryHealthEvaluator.assess(15.3, true))
        assertEquals(ChargingAssessment.NO_DATA, BatteryHealthEvaluator.assess(null, true))
    }
}
