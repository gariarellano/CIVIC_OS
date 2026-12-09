package com.civicos.core.model

import kotlinx.coroutines.flow.StateFlow

/**
 * Lecturas avanzadas de batería que requieren un sensor dedicado (por ejemplo,
 * un sensor de corriente tipo shunt o un monitor BLE en el borne).
 * Pendiente: ninguna implementación real existe en la fase 1.
 */
data class BatterySensorReading(
    val chargeCurrentAmps: Double? = null,
    val dischargeCurrentAmps: Double? = null,
    val batteryTempC: Double? = null,
    val stateOfChargePercent: Double? = null,
    val timestampMs: Long? = null,
)

interface BatterySensorProvider {
    val name: String
    val readings: StateFlow<BatterySensorReading>
    suspend fun start()
    suspend fun stop()
}
