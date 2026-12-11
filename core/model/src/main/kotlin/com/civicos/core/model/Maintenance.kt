package com.civicos.core.model

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Servicios de mantenimiento del Civic LX 2013 (1.8 R18Z1, automático 5 vel.).
 * Los intervalos son sugerencias editables por el usuario; no vienen del auto.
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
        "Aceite y filtro de aceite", "Cambio de aceite", 7_500, 6,
        "Aceite 0W-20. Entre 5,000 y 10,000 km según el uso; se adelanta solo con uso pesado.",
    ),
    AIR_FILTER("Filtro de aire del motor", "Filtro de aire", 20_000, null, "Antes si manejas en terracería o con mucho polvo."),
    CABIN_FILTER("Filtro de cabina (A/C)", "Filtro de cabina", 20_000, null, "Detrás de la guantera. Mejora el aire acondicionado."),
    TIRE_ROTATION("Rotación de llantas", "Rotación de llantas", 10_000, null, "Aprovecha para revisar presión y desgaste."),
    SPARK_PLUGS("Bujías", "Cambio de bujías", 100_000, null, "Bujías de iridio."),
    BRAKE_FLUID("Líquido de frenos", "Líquido de frenos", null, 24, "DOT 3 o DOT 4. Absorbe humedad con el tiempo."),
    COOLANT("Anticongelante", "Anticongelante", 100_000, 60, "Honda Type 2 (azul), sin mezclar con otros."),
    DRIVE_BELT("Banda de accesorios", "Revisión de banda", 100_000, null, "Revisar grietas, ruido y tensión."),
    TRANSMISSION_FLUID("Aceite de transmisión automática", "Aceite de transmisión", 50_000, null, "Sólo Honda ATF DW-1."),
    TUNE_UP("Afinación", "Afinación", null, 12, "Revisión general en el taller."),
    EMISSIONS_CHECK("Verificación vehicular", "Verificación", null, 6, "Ajusta los meses según lo que pida tu estado."),
    INSURANCE("Seguro del auto", "Renovar seguro", null, 12, "Fecha de renovación de la póliza."),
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
    val cost: Double?,
    val shop: String?,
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
        val parts = listOfNotNull(kmPhrase(), dayPhrase())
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

    /** Servicios que merecen un aviso al arrancar (por vencer o vencidos), del más urgente al menos. */
    fun reminders(statuses: List<MaintenanceStatus>): List<MaintenanceStatus> =
        statuses.filter { it.level == MaintenanceLevel.DUE || it.level == MaintenanceLevel.SOON }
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
