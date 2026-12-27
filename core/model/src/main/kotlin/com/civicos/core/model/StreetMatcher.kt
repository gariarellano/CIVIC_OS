package com.civicos.core.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

/** Importancia de la calle: decide su grosor en el mapa. */
enum class RoadKind { MAJOR, MEDIUM, MINOR }

/** Tramo de calle. [name] es null si OpenStreetMap no tiene su nombre. */
class StreetWay(val name: String?, val lats: DoubleArray, val lons: DoubleArray, val kind: RoadKind = RoadKind.MINOR) {
    internal val south = lats.min()
    internal val north = lats.max()
    internal val west = lons.min()
    internal val east = lons.max()
}

/** Cuadro del mapa cuyas calles se piden y guardan juntas (unos 3 km por lado). */
data class StreetCell(val row: Int, val col: Int) {
    val south: Double get() = row * SIZE_DEG
    val west: Double get() = col * SIZE_DEG
    val north: Double get() = south + SIZE_DEG
    val east: Double get() = west + SIZE_DEG

    companion object {
        const val SIZE_DEG = 0.03
        fun of(lat: Double, lon: Double) = StreetCell(floor(lat / SIZE_DEG).toInt(), floor(lon / SIZE_DEG).toInt())
    }
}

/**
 * Dice en qué calle vas a partir de la posición del GPS y las calles cercanas.
 *
 * Usa el rumbo para no confundir la calle que cruzas con la tuya, y sólo cambia de calle
 * cuando la nueva queda claramente mejor, para que el letrero no brinque en las esquinas.
 */
class StreetMatcher {
    private var current: StreetWay? = null

    /** @return la calle, o null si no hay ninguna lo bastante cerca (estacionamiento, terracería sin mapa...). */
    fun match(ways: List<StreetWay>, lat: Double, lon: Double, bearingDeg: Double?, accuracyM: Double?): StreetWay? {
        val reach = MAX_DISTANCE_M + (accuracyM ?: 0.0).coerceIn(0.0, 20.0)
        var best: StreetWay? = null
        var bestScore = Double.MAX_VALUE
        var sameStreet: StreetWay? = null
        var sameScore = Double.MAX_VALUE
        val previous = current
        for (way in ways) {
            val score = score(way, lat, lon, bearingDeg, reach) ?: continue
            if (score < bestScore) {
                bestScore = score
                best = way
            }
            val same = previous != null && (way === previous || (way.name != null && way.name == previous.name))
            if (same && score < sameScore) {
                sameScore = score
                sameStreet = way
            }
        }
        current = if (sameStreet != null && sameScore <= bestScore + STICKINESS_M) sameStreet else best
        return current
    }

    /** Metros al tramo más cercano, más un castigo si la calle no va hacia donde vas. */
    private fun score(way: StreetWay, lat: Double, lon: Double, bearingDeg: Double?, reach: Double): Double? {
        val mLat = 111_320.0
        val mLon = mLat * cos(Math.toRadians(lat))
        // Casi todas las calles quedan lejos: se descartan sin recorrer sus puntos.
        val dLat = reach / mLat
        val dLon = reach / mLon
        if (lat < way.south - dLat || lat > way.north + dLat || lon < way.west - dLon || lon > way.east + dLon) return null
        var best: Double? = null
        for (i in 0 until way.lats.size - 1) {
            val ax = (way.lons[i] - lon) * mLon
            val ay = (way.lats[i] - lat) * mLat
            val dx = (way.lons[i + 1] - way.lons[i]) * mLon
            val dy = (way.lats[i + 1] - way.lats[i]) * mLat
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val distance = hypot(ax + t * dx, ay + t * dy)
            if (distance > reach) continue
            val penalty = if (bearingDeg == null || len2 == 0.0) 0.0 else {
                val segment = Math.toDegrees(atan2(dx, dy))
                // La calle se puede recorrer en los dos sentidos: 0° es paralela y 90° es la que cruza.
                val diff = abs(((bearingDeg - segment) % 180.0 + 270.0) % 180.0 - 90.0)
                diff / 90.0 * CROSSING_PENALTY_M
            }
            val s = distance + penalty
            if (best == null || s < best) best = s
        }
        return best
    }

    private companion object {
        const val MAX_DISTANCE_M = 30.0
        const val CROSSING_PENALTY_M = 40.0
        const val STICKINESS_M = 6.0
    }
}
