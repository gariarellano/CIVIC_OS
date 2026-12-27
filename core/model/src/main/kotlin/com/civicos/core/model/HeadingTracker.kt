package com.civicos.core.model

/**
 * Rumbo y velocidad para girar el mapa. Completa lo que el receptor no manda con posiciones
 * seguidas y, parado o muy lento, conserva el último rumbo para que el mapa no dé vueltas solo.
 */
class HeadingTracker {
    data class Motion(val speedMs: Double?, val bearingDeg: Double?, val moving: Boolean)

    private class Point(val lat: Double, val lon: Double, val timeMs: Long)

    /** Última posición: para la velocidad. */
    private var last: Point? = null

    /** Última posición a 5 m o más: para el rumbo, sin el ruido del GPS. */
    private var anchor: Point? = null
    private var bearing: Double? = null

    /** Hay receptores que siempre mandan 0: sólo se le cree un 0 al que ya midió velocidad. */
    private var gpsMeasuresSpeed = false

    fun update(lat: Double, lon: Double, timeMs: Long, gpsSpeedMs: Double?, gpsBearingDeg: Double?): Motion {
        val derived = last?.let { p ->
            val dt = (timeMs - p.timeMs) / 1000.0
            if (dt in 0.5..10.0) MapFollow.distanceMeters(p.lat, p.lon, lat, lon) / dt else null
        }
        if (gpsSpeedMs != null && gpsSpeedMs >= MapFollow.MIN_SPEED_FOR_BEARING) gpsMeasuresSpeed = true
        val speed = if (gpsMeasuresSpeed && gpsSpeedMs != null) gpsSpeedMs else MapFollow.effectiveSpeed(gpsSpeedMs, derived)
        val moving = speed != null && speed >= MapFollow.MIN_SPEED_FOR_BEARING
        val a = anchor
        val farEnough = a == null || MapFollow.distanceMeters(a.lat, a.lon, lat, lon) >= MIN_STEP_M
        // Un 0 exacto es lo que mandan los receptores que no miden el rumbo.
        if (gpsBearingDeg != null && gpsBearingDeg != 0.0 && gpsSpeedMs != null && gpsSpeedMs >= MapFollow.MIN_SPEED_FOR_BEARING) {
            bearing = gpsBearingDeg
        } else if (moving && a != null && farEnough) {
            bearing = MapFollow.bearingDegrees(a.lat, a.lon, lat, lon)
        }
        last = Point(lat, lon, timeMs)
        if (farEnough) anchor = last
        return Motion(speed, bearing, moving)
    }

    companion object {
        private const val MIN_STEP_M = 5.0

        /** Giro más corto de [from] a [to], entre -180 y 180. */
        fun turn(from: Double, to: Double): Double = ((to - from) % 360.0 + 540.0) % 360.0 - 180.0
    }
}
