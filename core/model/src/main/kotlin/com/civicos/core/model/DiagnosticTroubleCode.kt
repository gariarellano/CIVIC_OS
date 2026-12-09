package com.civicos.core.model

/** Tipo de código según el modo OBD2 con el que se leyó. */
enum class DtcKind(val obdMode: String, val label: String) {
    STORED("03", "Almacenado"),
    PENDING("07", "Pendiente"),
    PERMANENT("0A", "Permanente"),
}

data class DiagnosticTroubleCode(
    /** Código en formato estándar, por ejemplo "P0133". */
    val code: String,
    val kind: DtcKind,
) {
    val system: DtcSystem
        get() = when (code.firstOrNull()) {
            'P' -> DtcSystem.POWERTRAIN
            'C' -> DtcSystem.CHASSIS
            'B' -> DtcSystem.BODY
            'U' -> DtcSystem.NETWORK
            else -> DtcSystem.UNKNOWN
        }

    /** El segundo carácter "1" o "3" (P1xxx, P3xxx) indica código específico del fabricante. */
    val isManufacturerSpecific: Boolean
        get() = code.length == 5 && (code[1] == '1' || code[1] == '3')
}

enum class DtcSystem(val label: String) {
    POWERTRAIN("Tren motriz"),
    CHASSIS("Chasis"),
    BODY("Carrocería"),
    NETWORK("Red de comunicación"),
    UNKNOWN("Desconocido"),
}

enum class DtcPriority(val label: String) {
    LOW("Baja"),
    MEDIUM("Media"),
    HIGH("Alta"),
    CRITICAL("Crítica"),
}
