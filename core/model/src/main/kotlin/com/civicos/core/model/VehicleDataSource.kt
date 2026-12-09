package com.civicos.core.model

import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato común para el simulador y el adaptador OBD2 real. La interfaz de
 * usuario sólo conoce esta abstracción.
 */
interface VehicleDataSource {
    val type: DataSourceType
    val snapshot: StateFlow<VehicleSnapshot>
    val connectionState: StateFlow<ConnectionState>

    suspend fun start()
    suspend fun stop()

    /** Lee códigos de falla (sólo lectura). Nunca borra códigos. */
    suspend fun readTroubleCodes(): DtcReadResult
}

data class DtcReadResult(
    val codes: List<DiagnosticTroubleCode>,
    /** Modos que el vehículo no respondió (p. ej. el modo 0A no está soportado). */
    val unsupportedKinds: Set<DtcKind> = emptySet(),
    val errorMessage: String? = null,
    val source: DataSourceType,
    val timestampMs: Long,
)
