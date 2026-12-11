package com.civicos.core.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reglas del mapa en tiempo real: acercamiento según la velocidad y rumbo
 * calculado entre dos posiciones GPS cuando el receptor no lo reporta.
 */
object MapFollow {
    /** Zoom cuando no se conoce la velocidad o vas parado. */
    const val DEFAULT_ZOOM = 17.0

    /** Diferencia mínima de zoom para moverlo (evita que el mapa "respire"). */
    const val ZOOM_HYSTERESIS = 0.4

    /** Abajo de esta velocidad (m/s) el rumbo del GPS no es confiable. */
    const val MIN_SPEED_FOR_BEARING = 1.5

    /** Más cerca en calles lentas, más lejos en carretera. */
    fun zoomForSpeed(speedKmh: Double?): Double = when {
        speedKmh == null -> DEFAULT_ZOOM
        speedKmh < 30 -> 17.5
        speedKmh < 60 -> 17.0
        speedKmh < 90 -> 16.0
        else -> 15.0
    }

    /** true si conviene mover el zoom de [current] a [target]. */
    fun shouldChangeZoom(current: Double, target: Double): Boolean =
        kotlin.math.abs(current - target) >= ZOOM_HYSTERESIS

    /**
     * Velocidad a usar (m/s): la del GPS si es confiable; si no la manda, o
     * manda casi 0 mientras las posiciones muestran que te mueves, la calculada
     * con distancia y tiempo entre dos posiciones reales. null si no hay ninguna.
     */
    fun effectiveSpeed(gpsSpeed: Double?, derivedSpeed: Double?): Double? = when {
        gpsSpeed == null -> derivedSpeed
        gpsSpeed < 0.5 && derivedSpeed != null && derivedSpeed >= MIN_SPEED_FOR_BEARING -> derivedSpeed
        else -> gpsSpeed
    }

    /** Distancia en metros entre dos puntos (haversine). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Rumbo inicial de 1 a 2 en grados (0 = norte, 90 = este). */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
