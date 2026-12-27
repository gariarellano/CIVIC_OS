package com.civicos.core.model

import kotlin.math.cos
import kotlin.math.sin

/**
 * Cámara del mapa: detrás del auto y viendo al frente. Pasa de metros (x al este, y al norte)
 * a pixeles con perspectiva. El auto siempre queda en ([carX], [carY]) apuntando hacia arriba.
 */
class MapCamera(
    private val eastM: Double,
    private val northM: Double,
    headingDeg: Double,
    private val pxPerMeter: Float,
    private val carX: Float,
    private val carY: Float,
    /** Altura del horizonte en la pantalla. */
    horizonY: Float,
) {
    private val c = cos(Math.toRadians(headingDeg)).toFloat()
    private val s = sin(Math.toRadians(headingDeg)).toFloat()

    /** Metros al frente donde las cosas ya se ven a la mitad de tamaño. */
    val depthM: Float = (carY - horizonY) / (pxPerMeter * TILT)

    /** Metros a la derecha del auto. */
    fun right(x: Float, y: Float): Float = (x - eastM).toFloat() * c - (y - northM).toFloat() * s

    /** Metros al frente del auto. */
    fun ahead(x: Float, y: Float): Float = (x - eastM).toFloat() * s + (y - northM).toFloat() * c

    /** Tamaño relativo a [ahead] metros: 1 junto al auto y 0 en el horizonte. */
    fun shrink(ahead: Float): Float = 1f / (1f + ahead / depthM)

    fun screenX(right: Float, ahead: Float): Float = carX + right * pxPerMeter * shrink(ahead)

    fun screenY(ahead: Float): Float = carY - ahead * pxPerMeter * TILT * shrink(ahead)

    companion object {
        private const val TILT = 0.8f
    }
}
