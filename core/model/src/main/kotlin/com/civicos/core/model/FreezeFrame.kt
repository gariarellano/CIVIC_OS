package com.civicos.core.model

/** Datos guardados por la computadora en el instante en que se registró la falla (modo 02). */
enum class FreezeFrameField(val label: String, val unit: String) {
    COOLANT_TEMP("Temperatura del motor", "°C"),
    RPM("RPM", "rpm"),
    SPEED("Velocidad", "km/h"),
    ENGINE_LOAD("Carga del motor", "%"),
    SHORT_TERM_FUEL_TRIM("Ajuste de combustible corto", "%"),
    LONG_TERM_FUEL_TRIM("Ajuste de combustible largo", "%"),
    MAP("Presión del múltiple", "kPa"),
    INTAKE_AIR_TEMP("Temperatura del aire", "°C"),
    THROTTLE("Acelerador", "%"),
}

data class FreezeFrame(
    /** Código que provocó la captura, o null si la ECU no lo reportó. */
    val triggerCode: String?,
    /** Sólo los valores que la ECU respondió; lo demás es N/D. */
    val values: Map<FreezeFrameField, Double>,
    val source: DataSourceType,
    val timestampMs: Long,
)

data class FreezeFrameResult(
    val frame: FreezeFrame?,
    val errorMessage: String? = null,
)

/**
 * Confirmación explícita del usuario para borrar códigos. Sólo la pantalla de
 * diagnóstico la crea, después de que el usuario acepta el aviso.
 */
class ClearCodesConfirmation(val confirmedAtMs: Long)

data class ClearCodesResult(
    val success: Boolean,
    val message: String,
    val source: DataSourceType,
    val timestampMs: Long,
)
