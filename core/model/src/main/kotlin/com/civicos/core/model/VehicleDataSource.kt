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

    /** Lee códigos de falla (sólo lectura). */
    suspend fun readTroubleCodes(): DtcReadResult

    /** Lee la foto del momento de la falla (modo 02, sólo lectura). */
    suspend fun readFreezeFrame(): FreezeFrameResult = FreezeFrameResult(null, "No disponible con esta fuente de datos")

    /**
     * Borra los códigos (modo 04). Nunca se llama de forma automática: requiere
     * la confirmación del usuario en la pantalla de diagnóstico.
     */
    suspend fun clearTroubleCodes(confirmation: ClearCodesConfirmation): ClearCodesResult
}

data class DtcReadResult(
    val codes: List<DiagnosticTroubleCode>,
    /** Modos que el vehículo no respondió (p. ej. el modo 0A no está soportado). */
    val unsupportedKinds: Set<DtcKind> = emptySet(),
    val errorMessage: String? = null,
    val source: DataSourceType,
    val timestampMs: Long,
    /** Si no es OK, la falta de códigos de bolsas de aire no significa que estén bien. */
    val airbagStatus: ModuleReadStatus = ModuleReadStatus.NOT_READ,
) {
    val engineCodes: List<DiagnosticTroubleCode> get() = codes.filter { it.module == DtcModule.ENGINE }
    val airbagCodes: List<DiagnosticTroubleCode> get() = codes.filter { it.module == DtcModule.AIRBAG }
}
