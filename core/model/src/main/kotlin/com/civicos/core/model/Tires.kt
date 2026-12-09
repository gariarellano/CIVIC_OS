package com.civicos.core.model

import kotlinx.coroutines.flow.StateFlow

enum class TirePosition(val label: String, val shortLabel: String) {
    FRONT_LEFT("Delantera izquierda", "DI"),
    FRONT_RIGHT("Delantera derecha", "DD"),
    REAR_LEFT("Trasera izquierda", "TI"),
    REAR_RIGHT("Trasera derecha", "TD"),
}

enum class TireStatus(val label: String) {
    OK("Normal"),
    LOW("Baja"),
    HIGH("Alta"),
    CRITICAL("Crítica"),
    NO_DATA("N/D"),
}

data class TireReading(
    val position: TirePosition,
    val pressurePsi: Double?,
    val temperatureC: Double?,
    val lastUpdatedMs: Long?,
    val sensorBatteryPercent: Int? = null,
) {
    fun status(spec: TirePressureSpec = TirePressureSpec.CIVIC_2013): TireStatus {
        val p = pressurePsi ?: return TireStatus.NO_DATA
        return when {
            p < spec.criticalLowPsi -> TireStatus.CRITICAL
            p < spec.lowPsi -> TireStatus.LOW
            p > spec.highPsi -> TireStatus.HIGH
            else -> TireStatus.OK
        }
    }
}

/**
 * Presión recomendada. Honda especifica 32 PSI (en frío) para el Civic LX 2013
 * en la etiqueta del marco de la puerta del conductor; verifíquelo en su unidad.
 */
data class TirePressureSpec(
    val recommendedPsi: Double,
    val lowPsi: Double,
    val criticalLowPsi: Double,
    val highPsi: Double,
) {
    companion object {
        val CIVIC_2013 = TirePressureSpec(
            recommendedPsi = 32.0,
            lowPsi = 28.0,
            criticalLowPsi = 24.0,
            highPsi = 38.0,
        )
    }
}

/** Origen posible de datos TPMS. */
enum class TpmsSourceType(val label: String, val implemented: Boolean) {
    SIMULATOR("Simulador", true),
    HONDA_OEM_DIAGNOSTIC("Sensores originales Honda vía diagnóstico", false),
    RF_315_MHZ("Receptor externo 315 MHz", false),
    BLUETOOTH_SENSORS("Sensores TPMS Bluetooth", false),
    USB_RECEIVER("Receptor USB", false),
}

/**
 * Proveedor de datos de neumáticos. Cada fuente (simulador, sensores BLE,
 * receptor 315 MHz, etc.) implementa esta interfaz.
 */
interface TpmsDataProvider {
    val sourceType: TpmsSourceType
    val readings: StateFlow<List<TireReading>>
    suspend fun start()
    suspend fun stop()
}
