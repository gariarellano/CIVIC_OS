package com.civicos.core.model

/** Clasificación estimada del sistema de carga. No es un diagnóstico definitivo. */
enum class ChargingAssessment(val label: String, val severity: Severity) {
    NO_DATA("Sin datos de voltaje", Severity.UNKNOWN),
    NORMAL_RESTING("Batería en reposo normal", Severity.OK),
    LOW_RESTING("Batería en reposo algo baja", Severity.WARNING),
    DISCHARGED("Batería descargada", Severity.DANGER),
    CHARGING_NORMAL("Sistema de carga normal", Severity.OK),
    /**
     * El Civic 2013 usa un sistema de carga variable (control ELD / ECM):
     * con baja demanda eléctrica el alternador puede dejar el voltaje cerca
     * de 12.4–12.8 V con el motor encendido. Eso NO se clasifica como falla.
     */
    CHARGING_VARIABLE_LOW("Carga variable (voltaje bajo normal en Honda)", Severity.OK),
    NOT_CHARGING("Posible falta de carga", Severity.DANGER),
    OVERCHARGING("Voltaje de carga alto", Severity.DANGER),
}

enum class Severity { OK, WARNING, DANGER, UNKNOWN }

data class BatteryThresholds(
    val restingLow: Double = 12.4,
    val restingDischarged: Double = 12.0,
    val runningVariableLow: Double = 12.3,
    val runningNotCharging: Double = 12.0,
    val runningNormalMin: Double = 13.2,
    val overcharge: Double = 15.0,
)

object BatteryHealthEvaluator {
    fun assess(
        voltage: Double?,
        engineRunning: Boolean?,
        thresholds: BatteryThresholds = BatteryThresholds(),
    ): ChargingAssessment {
        val v = voltage ?: return ChargingAssessment.NO_DATA
        if (v >= thresholds.overcharge) return ChargingAssessment.OVERCHARGING
        return if (engineRunning == true) {
            when {
                v < thresholds.runningNotCharging -> ChargingAssessment.NOT_CHARGING
                v < thresholds.runningVariableLow -> ChargingAssessment.NOT_CHARGING
                v < thresholds.runningNormalMin -> ChargingAssessment.CHARGING_VARIABLE_LOW
                else -> ChargingAssessment.CHARGING_NORMAL
            }
        } else {
            // Motor apagado o estado desconocido: se evalúa como reposo.
            when {
                v < thresholds.restingDischarged -> ChargingAssessment.DISCHARGED
                v < thresholds.restingLow -> ChargingAssessment.LOW_RESTING
                v <= 13.0 -> ChargingAssessment.NORMAL_RESTING
                // Más de 13 V con motor "apagado" suele indicar que realmente está encendido
                // o carga superficial; no se marca como falla.
                else -> ChargingAssessment.NORMAL_RESTING
            }
        }
    }
}
