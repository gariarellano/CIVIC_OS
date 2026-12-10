package com.civicos.core.model

/** Resumen de un viaje. Los litros son null si no hubo datos de MAF suficientes. */
data class TripStats(
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val fuelLiters: Double?,
    val movingMs: Long,
    val idleMs: Long,
    val maxSpeedKmh: Double,
    val source: DataSourceType,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0)

    /** Velocidad promedio en movimiento (sin contar ralentí). */
    val averageSpeedKmh: Double?
        get() = if (movingMs >= 10_000) distanceKm / (movingMs / 3_600_000.0) else null

    val averageKmPerLiter: Double? get() = FuelEconomy.averageKmPerLiter(distanceKm, fuelLiters)
}

/**
 * Detecta el inicio y el fin de un viaje y acumula distancia, combustible y
 * tiempos integrando las fotografías del vehículo. Lógica pura y probable.
 *
 * - Un viaje empieza cuando el motor está encendido o el auto se mueve.
 * - Termina cuando el motor lleva [engineOffEndMs] apagado, cuando los datos
 *   dejan de llegar durante [noDataEndMs] o cuando cambia la fuente de datos.
 * - Entre dos muestras separadas por más de [maxGapMs] no se integra nada
 *   (no se inventa distancia durante un corte de comunicación).
 */
class TripTracker(
    private val maxGapMs: Long = 5_000L,
    private val engineOffEndMs: Long = 30_000L,
    private val noDataEndMs: Long = 120_000L,
    private val minDistanceToSaveKm: Double = 0.2,
    private val minDurationToSaveMs: Long = 60_000L,
) {
    private var active: Accumulator? = null
    private var lastSample: VehicleSnapshot? = null

    /** Viaje en curso, o null si no hay ninguno. */
    val current: TripStats? get() = active?.toStats()

    /**
     * Procesa una nueva fotografía. Devuelve el viaje terminado (si al
     * procesarla terminó uno que merece guardarse).
     */
    fun onSnapshot(s: VehicleSnapshot): TripStats? {
        if (s.source == DataSourceType.NONE || s.timestampMs == 0L) return null
        var finished: TripStats? = null
        val trip = active
        if (trip != null && trip.source != s.source) {
            finished = close()
        }
        val prev = lastSample?.takeIf { it.source == s.source }
        lastSample = s

        val moving = (s.speedKmh ?: 0.0) >= 1.0
        val running = s.engineRunning == true

        var acc = active
        if (acc == null) {
            if (!running && !moving) return finished
            acc = Accumulator(startMs = s.timestampMs, source = s.source)
            active = acc
            acc.lastActiveMs = s.timestampMs
            acc.lastMs = s.timestampMs
            acc.maxSpeed = s.speedKmh ?: 0.0
            return finished
        }

        if (prev != null) {
            val dt = s.timestampMs - prev.timestampMs
            if (dt in 1..maxGapMs) acc.integrate(prev, dt)
        }
        acc.lastMs = maxOf(acc.lastMs, s.timestampMs)
        s.speedKmh?.let { acc.maxSpeed = maxOf(acc.maxSpeed, it) }
        if (running || moving) acc.lastActiveMs = s.timestampMs

        if (s.engineRunning == false && !moving && s.timestampMs - acc.lastActiveMs >= engineOffEndMs) {
            return close() ?: finished
        }
        return finished
    }

    /** Llamar periódicamente: cierra el viaje si dejaron de llegar datos. */
    fun onTick(nowMs: Long): TripStats? {
        val acc = active ?: return null
        return if (nowMs - acc.lastMs >= noDataEndMs) close() else null
    }

    /** Cierra el viaje en curso (p. ej. al cambiar de fuente). */
    fun close(): TripStats? {
        val acc = active ?: return null
        active = null
        val stats = acc.toStats(endMs = acc.lastActiveMs)
        return if (stats.distanceKm >= minDistanceToSaveKm || stats.durationMs >= minDurationToSaveMs) stats else null
    }

    private class Accumulator(val startMs: Long, val source: DataSourceType) {
        var lastMs = startMs
        var lastActiveMs = startMs
        var distanceKm = 0.0
        var fuelLiters = 0.0
        var fuelKnownMs = 0L
        var integratedMs = 0L
        var movingMs = 0L
        var idleMs = 0L
        var maxSpeed = 0.0

        fun integrate(prev: VehicleSnapshot, dt: Long) {
            val hours = dt / 3_600_000.0
            val speed = prev.speedKmh
            if (speed != null) distanceKm += speed * hours
            integratedMs += dt
            prev.fuelRateLitersPerHour?.let {
                fuelLiters += it * hours
                fuelKnownMs += dt
            }
            when {
                (speed ?: 0.0) >= 1.0 -> movingMs += dt
                prev.engineRunning == true -> idleMs += dt
            }
        }

        fun toStats(endMs: Long = lastMs) = TripStats(
            startMs = startMs,
            endMs = endMs,
            distanceKm = distanceKm,
            // Si faltó el dato de MAF en más del 20 % del tiempo, el total no es confiable.
            fuelLiters = if (integratedMs > 0 && fuelKnownMs >= integratedMs * 0.8) fuelLiters else null,
            movingMs = movingMs,
            idleMs = idleMs,
            maxSpeedKmh = maxSpeed,
            source = source,
        )
    }
}
