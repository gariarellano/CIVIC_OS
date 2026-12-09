package com.civicos.vehicle.obd

/** Resultado de enviar un comando al ELM327. */
sealed interface Elm327Response {
    /** Líneas de respuesta ya limpias (sin eco, sin "SEARCHING...", sin prompt). */
    data class Data(val lines: List<String>) : Elm327Response
    data object NoData : Elm327Response
    data class Error(val type: Elm327ErrorType, val raw: String) : Elm327Response
    data class Timeout(val command: String, val timeoutMs: Long) : Elm327Response
}

enum class Elm327ErrorType(val token: String, val description: String) {
    UNKNOWN_COMMAND("?", "Comando no reconocido por el adaptador"),
    UNABLE_TO_CONNECT("UNABLE TO CONNECT", "El adaptador no pudo comunicarse con la ECU"),
    CAN_ERROR("CAN ERROR", "Error en el bus CAN"),
    BUS_ERROR("BUS ERROR", "Error en el bus"),
    BUS_BUSY("BUS BUSY", "Bus ocupado"),
    BUFFER_FULL("BUFFER FULL", "Búfer del adaptador lleno"),
    DATA_ERROR("DATA ERROR", "Error de datos"),
    RX_ERROR("<RX ERROR", "Error de recepción"),
    FB_ERROR("FB ERROR", "Error de retroalimentación"),
    STOPPED("STOPPED", "Operación interrumpida"),
    LOW_VOLTAGE_RESET("LV RESET", "Reinicio por bajo voltaje"),
    ACTIVITY_ALERT("ACT ALERT", "Sin actividad; el adaptador entrará en reposo"),
    GENERIC_ERROR("ERROR", "Error del adaptador"),
}
