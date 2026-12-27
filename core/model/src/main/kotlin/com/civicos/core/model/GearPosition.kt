package com.civicos.core.model

/** Posición de la palanca de la transmisión automática de 5 velocidades. */
enum class GearPosition(val label: String) {
    PARK("P"),
    REVERSE("R"),
    NEUTRAL("N"),
    DRIVE("D"),
    THIRD("D3"),
    SECOND("2"),
    FIRST("1"),
}
