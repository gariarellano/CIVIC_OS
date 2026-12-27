package com.civicos.vehicle.obd

/**
 * Definición de un parámetro consultable. Los PIDs estándar SAE J1979 se
 * definen en [StandardPid]; los PIDs propietarios de Honda (modo 22, etc.)
 * podrán registrarse en el futuro implementando esta interfaz una vez que
 * se hayan investigado y verificado en el vehículo.
 */
interface PidDefinition {
    /** Modo de servicio en hexadecimal, p. ej. "01". */
    val mode: String
    /** Identificador del parámetro en hexadecimal, p. ej. "0C". */
    val pid: String
    val displayName: String
    val unit: String
    /** Número de bytes de datos esperados tras el encabezado de respuesta. */
    val dataBytes: Int

    val command: String get() = mode + pid

    fun decode(data: IntArray): Double
}

/** PIDs estándar del modo 01 implementados en la fase 1. Fórmulas según SAE J1979. */
enum class StandardPid(
    override val pid: String,
    override val displayName: String,
    override val unit: String,
    override val dataBytes: Int,
    private val formula: (IntArray) -> Double,
) : PidDefinition {
    ENGINE_LOAD("04", "Carga calculada del motor", "%", 1, { d -> d[0] * 100.0 / 255.0 }),
    COOLANT_TEMP("05", "Temperatura del refrigerante", "°C", 1, { d -> d[0] - 40.0 }),
    SHORT_TERM_FUEL_TRIM_B1("06", "Ajuste de combustible corto (banco 1)", "%", 1, { d -> (d[0] - 128) * 100.0 / 128.0 }),
    LONG_TERM_FUEL_TRIM_B1("07", "Ajuste de combustible largo (banco 1)", "%", 1, { d -> (d[0] - 128) * 100.0 / 128.0 }),
    INTAKE_MANIFOLD_PRESSURE("0B", "Presión absoluta del múltiple", "kPa", 1, { d -> d[0].toDouble() }),
    ENGINE_RPM("0C", "RPM del motor", "rpm", 2, { d -> (256 * d[0] + d[1]) / 4.0 }),
    VEHICLE_SPEED("0D", "Velocidad", "km/h", 1, { d -> d[0].toDouble() }),
    INTAKE_AIR_TEMP("0F", "Temperatura del aire de admisión", "°C", 1, { d -> d[0] - 40.0 }),
    MAF_AIR_FLOW("10", "Flujo de aire MAF", "g/s", 2, { d -> (256 * d[0] + d[1]) / 100.0 }),
    THROTTLE_POSITION("11", "Posición del acelerador", "%", 1, { d -> d[0] * 100.0 / 255.0 }),
    FUEL_LEVEL("2F", "Nivel de combustible", "%", 1, { d -> d[0] * 100.0 / 255.0 }),
    DISTANCE_SINCE_CLEAR("31", "Distancia desde que se borraron los códigos", "km", 2, { d -> (256 * d[0] + d[1]).toDouble() }),
    CONTROL_MODULE_VOLTAGE("42", "Voltaje del módulo de control", "V", 2, { d -> (256 * d[0] + d[1]) / 1000.0 }),
    /** Temperatura del aire exterior (sensor ambiente). Solo se consulta si la ECU lo marca como soportado en el bloque 0140. */
    AMBIENT_AIR_TEMP("46", "Temperatura exterior", "°C", 1, { d -> d[0] - 40.0 }),
    ENGINE_OIL_TEMP("5C", "Temperatura del aceite", "°C", 1, { d -> d[0] - 40.0 }),
    ;

    override val mode: String get() = "01"
    val pidNumber: Int get() = pid.toInt(16)

    override fun decode(data: IntArray): Double {
        require(data.size >= dataBytes) { "PID $pid requiere $dataBytes bytes, recibió ${data.size}" }
        return formula(data)
    }

    companion object {
        fun fromPid(pid: Int): StandardPid? = entries.firstOrNull { it.pidNumber == pid }
    }
}
