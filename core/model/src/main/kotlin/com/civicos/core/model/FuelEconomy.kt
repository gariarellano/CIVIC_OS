package com.civicos.core.model

/**
 * Cálculos de consumo a partir de la velocidad (PID 0D) y del flujo de
 * combustible estimado con el sensor MAF (PID 10).
 *
 * Son estimaciones: suponen mezcla estequiométrica (14.7:1), así que en
 * aceleración fuerte o con corte de inyección en desaceleración el valor
 * real puede diferir. La interfaz debe mostrarlos como "calculados".
 */
object FuelEconomy {
    /** Por debajo de esta velocidad no tiene sentido hablar de km/L (ralentí). */
    const val MIN_SPEED_KMH = 3.0
    private const val MIN_FUEL_RATE_LPH = 0.05
    /** Tope de visualización: con el pie fuera del acelerador el valor se dispara. */
    const val MAX_DISPLAY_KM_PER_L = 99.9
    /** Distancia mínima de un viaje para reportar un promedio de consumo. */
    const val MIN_DISTANCE_FOR_AVERAGE_KM = 0.5
    private const val MIN_FUEL_FOR_AVERAGE_L = 0.02

    /** Consumo instantáneo en km/L, o null en ralentí o sin datos. */
    fun instantKmPerLiter(speedKmh: Double?, fuelRateLph: Double?): Double? {
        if (speedKmh == null || fuelRateLph == null) return null
        if (speedKmh < MIN_SPEED_KMH || fuelRateLph < MIN_FUEL_RATE_LPH) return null
        return (speedKmh / fuelRateLph).coerceAtMost(MAX_DISPLAY_KM_PER_L)
    }

    /** Rendimiento promedio en km/L para una distancia y un volumen dados. */
    fun averageKmPerLiter(distanceKm: Double, fuelLiters: Double?): Double? {
        if (fuelLiters == null || distanceKm < MIN_DISTANCE_FOR_AVERAGE_KM || fuelLiters < MIN_FUEL_FOR_AVERAGE_L) return null
        return distanceKm / fuelLiters
    }

    fun kmPerLiterToLitersPer100Km(kmPerLiter: Double?): Double? =
        kmPerLiter?.takeIf { it > 0 }?.let { 100.0 / it }

    fun kmPerLiterToMpgUs(kmPerLiter: Double?): Double? = kmPerLiter?.let { it * 2.352145 }
}
