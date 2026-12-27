package com.civicos.core.model

/**
 * Fotografía inmutable del estado del vehículo.
 *
 * Regla: un valor `null` significa "no disponible" (se muestra como N/D).
 * Nunca se rellenan valores por defecto que puedan parecer reales.
 */
data class VehicleSnapshot(
    val source: DataSourceType = DataSourceType.NONE,
    /** Momento (epoch ms) en que se actualizó por última vez algún valor. */
    val timestampMs: Long = 0L,
    val engineRunning: Boolean? = null,
    /** Testigo MIL (Check Engine) según el PID 0101. */
    val checkEngineOn: Boolean? = null,
    /** Número de DTC confirmados reportados por el PID 0101. */
    val reportedDtcCount: Int? = null,
    val speedKmh: Double? = null,
    val rpm: Double? = null,
    val coolantTempC: Double? = null,
    val intakeAirTempC: Double? = null,
    val throttlePercent: Double? = null,
    val engineLoadPercent: Double? = null,
    val manifoldPressureKpa: Double? = null,
    val fuelLevelPercent: Double? = null,
    /** Voltaje del módulo de control (PID 0142). */
    val controlModuleVoltage: Double? = null,
    /** Voltaje medido por el propio adaptador ELM327 (comando ATRV). */
    val adapterVoltage: Double? = null,
    val mafGramsPerSecond: Double? = null,
    val oilTempC: Double? = null,
    val shortTermFuelTrimPercent: Double? = null,
    val longTermFuelTrimPercent: Double? = null,
    /** Posición de la palanca (no es la marcha 1–5 que lleva puesta la transmisión). */
    val gear: GearPosition? = null,
    /** Pedal del freno pisado. Sólo se conoce con el auto detenido. */
    val brakePressed: Boolean? = null,
    val acOn: Boolean? = null,
    /** Presión del gas del A/C. La unidad (kPa) falta confirmarla con un manómetro. */
    val acPressureKpa: Double? = null,
    /** Temperatura del aceite de la transmisión (ATF). */
    val transmissionTempC: Double? = null,
    /** Segundos que tiene cada lectura Honda que ya pasó de 5 s; las recientes no aparecen. */
    val agedReadings: Map<HondaReading, Int> = emptyMap(),
    val doors: DoorState? = null,
    val headlightsOn: Boolean? = null,
    /** Consumo instantáneo estimado en litros por hora. */
    val fuelRateLitersPerHour: Double? = null,
    val outsideTempC: Double? = null,
    /** Km recorridos desde que se borraron los códigos (PID 0131). La computadora los cuenta sola. */
    val distanceSinceClearKm: Int? = null,
    val activeWarnings: Set<VehicleWarning> = emptySet(),
) {
    /** Mejor voltaje disponible: primero el de la ECU, después el del adaptador. */
    val batteryVoltage: Double? get() = controlModuleVoltage ?: adapterVoltage

    fun isStale(nowMs: Long, thresholdMs: Long = DEFAULT_STALE_THRESHOLD_MS): Boolean =
        source != DataSourceType.NONE && (timestampMs == 0L || nowMs - timestampMs > thresholdMs)

    companion object {
        const val DEFAULT_STALE_THRESHOLD_MS = 5_000L
        val EMPTY = VehicleSnapshot()
    }
}

/** Lecturas Honda que se piden por turnos y por eso caducan cada una por su lado. */
enum class HondaReading { GEAR, AC, AC_PRESSURE, TRANSMISSION_TEMP }

/** Advertencias calculadas por Civic OS (no sustituyen los testigos del tablero). */
enum class VehicleWarning(val label: String) {
    CHECK_ENGINE("Check Engine (DTC presente)"),
    OVERHEATING("Temperatura del motor alta"),
    LOW_BATTERY("Voltaje de batería bajo"),
    OVERVOLTAGE("Voltaje de carga alto"),
    LOW_FUEL("Combustible bajo"),
    DOOR_OPEN("Puerta abierta"),
    TIRE_PRESSURE("Presión de neumáticos fuera de rango"),
}
