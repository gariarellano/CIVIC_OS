package com.civicos.core.model

/**
 * Estimaciones derivadas. Todas son aproximaciones y la interfaz debe
 * presentarlas como "estimadas".
 */
object RangeEstimator {
    /** Capacidad del tanque del Civic 2013: 13.2 galones EE. UU. ≈ 50 L. */
    const val CIVIC_2013_TANK_LITERS = 50.0

    /** Consumo combinado nominal aproximado (≈ 32 mpg EE. UU.). */
    const val CIVIC_2013_NOMINAL_L_PER_100KM = 7.4

    private const val STOICHIOMETRIC_AFR = 14.7
    private const val GASOLINE_DENSITY_G_PER_L = 745.0

    fun estimateRangeKm(
        fuelLevelPercent: Double?,
        litersPer100Km: Double = CIVIC_2013_NOMINAL_L_PER_100KM,
        tankLiters: Double = CIVIC_2013_TANK_LITERS,
    ): Double? {
        val pct = fuelLevelPercent ?: return null
        if (litersPer100Km <= 0.0) return null
        val liters = tankLiters * pct.coerceIn(0.0, 100.0) / 100.0
        return liters / litersPer100Km * 100.0
    }

    /** Consumo instantáneo a partir del flujo MAF, suponiendo mezcla estequiométrica. */
    fun fuelRateFromMaf(mafGramsPerSecond: Double?): Double? =
        mafGramsPerSecond?.let { it * 3600.0 / (STOICHIOMETRIC_AFR * GASOLINE_DENSITY_G_PER_L) }
}
