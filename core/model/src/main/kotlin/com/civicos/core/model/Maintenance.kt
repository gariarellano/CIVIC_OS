package com.civicos.core.model

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Servicios de mantenimiento del Civic LX 2013 (1.8 R18Z1, automático 5 vel.).
 * Lista corta a propósito: los cuatro servicios que más importan. Los intervalos
 * son sugerencias generales; no vienen del auto.
 * Todas las distancias de mantenimiento se manejan en kilómetros.
 */
enum class MaintenanceItem(
    val label: String,
    /** Texto corto para avisos: "Cambio de aceite en 300 km". */
    val shortLabel: String,
    val defaultKm: Int?,
    val defaultMonths: Int?,
    val hint: String,
) {
    OIL(
        "Cambio de aceite", "Cambio de aceite", 5_000, 6,
        "Aceite 0W-20 y filtro. Se adelanta solo si detecta uso pesado.",
    ),
    TUNE_UP("Afinación (filtros y bujías)", "Afinación", 20_000, null, "Filtro de aire, filtro de cabina y bujías."),
    BRAKES_TIRES("Frenos y llantas", "Revisión de frenos y llantas", 10_000, null, "Revisar balatas, rotar llantas y checar presión."),
    COOLANT("Anticongelante", "Cambio de anticongelante", 40_000, 24, "Honda Type 2 (azul), sin mezclar con otros."),
    ;

    val defaultInterval: MaintenanceInterval get() = MaintenanceInterval(defaultKm, defaultMonths)
}

/** Cada cuánto se hace un servicio. Un valor null significa que no se mide por ese criterio. */
data class MaintenanceInterval(val km: Int?, val months: Int?) {
    val isEmpty: Boolean get() = (km == null || km <= 0) && (months == null || months <= 0)
}

/** Servicio realizado. [odometerKm] es null si el usuario no conocía el kilometraje. */
data class MaintenanceRecord(
    val id: Long = 0,
    val item: MaintenanceItem,
    val dateMs: Long,
    val odometerKm: Double?,
)

enum class MaintenanceLevel { OK, SOON, DUE, UNKNOWN }

data class MaintenanceStatus(
    val item: MaintenanceItem,
    val interval: MaintenanceInterval,
    val last: MaintenanceRecord?,
    /** Km que faltan (negativo si ya se pasó). Null si no se puede calcular. */
    val remainingKm: Double?,
    /** Días que faltan (negativo si ya venció). Null si no se puede calcular. */
    val remainingDays: Long?,
    /** Parte del intervalo ya usada (1.0 = vencido). Null si no se puede calcular. */
    val usedFraction: Double?,
    val level: MaintenanceLevel,
    /** Motivo por el que se adelantó el aviso (sólo aceite), o null. */
    val severeReason: String? = null,
    val kmFraction: Double? = null,
    val dayFraction: Double? = null,
) {
    /** "en 300 km o en 2 meses", "pasado por 200 km", etc. */
    fun remainingText(): String {
        // Si un criterio ya venció, sólo se muestra ése (no "pasado por 2,000 km o en 6 meses").
        val overdueKm = remainingKm?.let { it <= 0 } == true
        val overdueDays = remainingDays?.let { it < 0 } == true
        val parts = when {
            overdueKm || overdueDays -> listOfNotNull(kmPhrase()?.takeIf { overdueKm }, dayPhrase()?.takeIf { overdueDays })
            else -> listOfNotNull(kmPhrase(), dayPhrase())
        }
        return if (parts.isEmpty()) "Sin registro" else parts.joinToString(" o ")
    }

    /** Aviso corto con el criterio más cercano: "Cambio de aceite en 300 km". */
    fun reminderText(): String {
        val km = kmPhrase()
        val days = dayPhrase()
        val pick = when {
            km != null && days != null -> if ((kmFraction ?: 0.0) >= (dayFraction ?: 0.0)) km else days
            else -> km ?: days
        }
        return if (pick == null) item.shortLabel else "${item.shortLabel} $pick"
    }

    private fun kmPhrase(): String? = remainingKm?.let { km ->
        val r = km.roundToLong()
        if (r > 0) "en ${formatThousands(r)} km" else if (r == 0L) "ya toca" else "pasado por ${formatThousands(-r)} km"
    }

    private fun dayPhrase(): String? = remainingDays?.let { d ->
        when {
            d > 0 -> "en ${daysText(d)}"
            d == 0L -> "vence hoy"
            else -> "vencido hace ${daysText(-d)}"
        }
    }

    private fun daysText(d: Long): String = when {
        d == 1L -> "1 día"
        d < 45 -> "$d días"
        else -> {
            val months = (d / 30.4).roundToLong()
            if (months == 1L) "1 mes" else "$months meses"
        }
    }

    companion object {
        fun formatThousands(v: Long): String = String.format(java.util.Locale.US, "%,d", v)
    }
}

/**
 * Calcula el estado de cada servicio. Lógica pura y probable.
 */
object MaintenanceEvaluator {
    const val SOON_FRACTION = 0.85
    const val SOON_KM = 500.0
    const val SOON_DAYS = 15L
    /** Con uso pesado el aceite se cambia al 75 % del intervalo. */
    const val SEVERE_OIL_FACTOR = 0.75
    private const val DAY_MS = 86_400_000L

    fun evaluate(
        item: MaintenanceItem,
        interval: MaintenanceInterval,
        last: MaintenanceRecord?,
        odometerKm: Double?,
        nowMs: Long,
        severeReason: String? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): MaintenanceStatus {
        val severe = item == MaintenanceItem.OIL && severeReason != null
        val effectiveKm = interval.km?.takeIf { it > 0 }?.let { if (severe) it * SEVERE_OIL_FACTOR else it.toDouble() }
        val months = interval.months?.takeIf { it > 0 }

        var remainingKm: Double? = null
        var kmFraction: Double? = null
        if (last?.odometerKm != null && odometerKm != null && effectiveKm != null) {
            val used = (odometerKm - last.odometerKm).coerceAtLeast(0.0)
            remainingKm = effectiveKm - used
            kmFraction = used / effectiveKm
        }

        var remainingDays: Long? = null
        var dayFraction: Double? = null
        if (last != null && months != null) {
            val dueMs = Instant.ofEpochMilli(last.dateMs).atZone(zone).plusMonths(months.toLong()).toInstant().toEpochMilli()
            val span = (dueMs - last.dateMs).coerceAtLeast(1)
            val left = dueMs - nowMs
            remainingDays = Math.floorDiv(left, DAY_MS)
            dayFraction = (nowMs - last.dateMs).coerceAtLeast(0).toDouble() / span
        }

        val used = listOfNotNull(kmFraction, dayFraction).maxOrNull()
        val level = when {
            used == null -> MaintenanceLevel.UNKNOWN
            used >= 1.0 || (remainingKm != null && remainingKm <= 0) || (remainingDays != null && remainingDays < 0) -> MaintenanceLevel.DUE
            used >= SOON_FRACTION || (remainingKm != null && remainingKm <= SOON_KM) ||
                (remainingDays != null && remainingDays <= SOON_DAYS) -> MaintenanceLevel.SOON
            else -> MaintenanceLevel.OK
        }
        return MaintenanceStatus(
            item = item,
            interval = interval,
            last = last,
            remainingKm = remainingKm,
            remainingDays = remainingDays,
            usedFraction = used,
            level = level,
            severeReason = if (severe) severeReason else null,
            kmFraction = kmFraction,
            dayFraction = dayFraction,
        )
    }

    /** El servicio más urgente que conviene mostrar en el inicio, o null si no hay datos. */
    fun nextService(statuses: List<MaintenanceStatus>): MaintenanceStatus? =
        statuses.filter { it.usedFraction != null }
            .sortedWith(compareByDescending<MaintenanceStatus> { it.level.urgency }.thenByDescending { it.usedFraction })
            .firstOrNull()

    /** Servicios que ya tocan (vencidos), para el aviso al arrancar, del más urgente al menos. */
    fun reminders(statuses: List<MaintenanceStatus>): List<MaintenanceStatus> =
        statuses.filter { it.level == MaintenanceLevel.DUE }
            .sortedWith(compareByDescending<MaintenanceStatus> { it.level.urgency }.thenByDescending { it.usedFraction })

    private val MaintenanceLevel.urgency: Int
        get() = when (this) {
            MaintenanceLevel.DUE -> 3
            MaintenanceLevel.SOON -> 2
            MaintenanceLevel.OK -> 1
            MaintenanceLevel.UNKNOWN -> 0
        }
}

/**
 * Detecta uso pesado del motor para adelantar el cambio de aceite:
 * muchos viajes cortos (el aceite no alcanza a calentarse) o minutos con el
 * refrigerante muy caliente. Sólo cuenta datos reales del OBD2.
 */
object SevereUseDetector {
    const val SHORT_TRIP_KM = 8.0
    const val MIN_TRIPS = 5
    const val SHORT_TRIP_SHARE = 0.6
    const val HOT_COOLANT_C = 105.0
    const val HOT_MINUTES = 10.0

    fun reason(tripDistancesKm: List<Double>, hotMinutes: Double): String? {
        val reasons = mutableListOf<String>()
        if (tripDistancesKm.size >= MIN_TRIPS) {
            val short = tripDistancesKm.count { it < SHORT_TRIP_KM }
            if (short.toDouble() / tripDistancesKm.size >= SHORT_TRIP_SHARE) {
                reasons += "muchos viajes cortos ($short de ${tripDistancesKm.size})"
            }
        }
        if (hotMinutes >= HOT_MINUTES) {
            reasons += "motor arriba de ${HOT_COOLANT_C.toInt()} °C por ${hotMinutes.toInt()} min"
        }
        return if (reasons.isEmpty()) null else "Aviso adelantado: " + reasons.joinToString(" y ")
    }
}

/**
 * Kilometraje actual = kilometraje capturado del tablero + km de los viajes
 * reales terminados después de capturarlo + km del viaje real en curso −
 * la parte del viaje que ya iba en curso al capturarlo.
 */
object OdometerCalculator {
    fun current(baseKm: Double?, savedTripsKm: Double, currentTripKm: Double, offsetKm: Double): Double? =
        baseKm?.let { (it + savedTripsKm + currentTripKm - offsetKm).coerceAtLeast(it) }
}

/**
 * Kilometraje apoyado en el contador «km desde que se borraron los códigos» de la computadora,
 * que avanza aunque Civic OS esté apagado. Cuenta de km en km, así que es aproximado.
 *
 * @param anchorKm kilometraje que corresponde a [anchorCounter].
 * @param lastCounter última lectura vista del contador.
 * @param needsConfirmation el contador se reinició o saltó: conviene volver a capturar el tablero.
 */
data class CounterOdometer(
    val anchorKm: Double,
    val anchorCounter: Int,
    val lastCounter: Int = anchorCounter,
    val needsConfirmation: Boolean = false,
) {
    val km: Double get() = anchorKm + (lastCounter - anchorCounter)

    fun onReading(counter: Int): CounterOdometer = when {
        // El PID se queda en su tope: a partir de ahí ya no cuenta.
        counter >= SATURATED -> copy(needsConfirmation = true)
        // Borraron los códigos o desconectaron la batería: se sigue desde lo último conocido.
        // Lo recorrido entre la última lectura y el reinicio se perdió, por eso se pide confirmar.
        counter < lastCounter -> CounterOdometer(anchorKm = km, anchorCounter = 0, lastCounter = counter, needsConfirmation = true)
        counter - lastCounter > SUSPICIOUS_JUMP_KM -> copy(lastCounter = counter, needsConfirmation = true)
        else -> copy(lastCounter = counter)
    }

    companion object {
        const val SATURATED = 65_535
        const val SUSPICIOUS_JUMP_KM = 5_000
    }
}
