package com.civicos.core.model

/**
 * Puntaje de 0 a 100 de "Salud del auto" para la pantalla Salud.
 *
 * No es un diagnóstico: resume lo que Civic OS ya sabe (alertas activas, códigos
 * reportados por la ECU, sistema de carga y mantenimiento pendiente). Sin una
 * fuente de datos no se calcula y se muestra N/D.
 */
data class HealthScore(
    /** 0–100, o null si no hay datos. */
    val value: Int?,
    val level: Severity,
    /** Motivos que bajaron el puntaje, en el orden en que pesan. */
    val reasons: List<String>,
) {
    val label: String
        get() = when {
            value == null -> "Sin datos"
            value >= 90 -> "Excelente"
            value >= 75 -> "Bien"
            value >= 50 -> "Revisar pronto"
            else -> "Atención"
        }

    companion object {
        fun evaluate(
            snapshot: VehicleSnapshot,
            warnings: Set<VehicleWarning>,
            charging: ChargingAssessment,
            nextService: MaintenanceLevel?,
            airbagCodes: Int = 0,
        ): HealthScore {
            if (snapshot.source == DataSourceType.NONE) return HealthScore(null, Severity.UNKNOWN, emptyList())
            var score = 100
            val reasons = mutableListOf<String>()

            val codes = snapshot.reportedDtcCount ?: 0
            if (codes > 0 || snapshot.checkEngineOn == true || VehicleWarning.CHECK_ENGINE in warnings) {
                score -= (codes.coerceAtLeast(1) * 12).coerceAtMost(36)
                reasons += if (codes > 0) "$codes código(s) de falla" else "Check Engine encendido"
            }
            if (airbagCodes > 0) {
                score -= 15
                reasons += "Código guardado en las bolsas de aire"
            }
            if (VehicleWarning.OVERHEATING in warnings) {
                score -= 30
                reasons += VehicleWarning.OVERHEATING.label
            }
            when (charging.severity) {
                Severity.DANGER -> { score -= 20; reasons += charging.label }
                Severity.WARNING -> { score -= 8; reasons += charging.label }
                else -> Unit
            }
            when (nextService) {
                MaintenanceLevel.DUE -> { score -= 15; reasons += "Mantenimiento vencido" }
                MaintenanceLevel.SOON -> { score -= 5; reasons += "Mantenimiento próximo" }
                else -> Unit
            }
            val counted = setOf(
                VehicleWarning.CHECK_ENGINE, VehicleWarning.OVERHEATING,
                VehicleWarning.LOW_BATTERY, VehicleWarning.OVERVOLTAGE,
            )
            warnings.filter { it !in counted }.forEach { w ->
                score -= 5
                reasons += w.label
            }
            if (VehicleWarning.OVERVOLTAGE in warnings) {
                score -= 15
                reasons += VehicleWarning.OVERVOLTAGE.label
            }
            if (VehicleWarning.LOW_BATTERY in warnings && charging.severity != Severity.DANGER) {
                score -= 15
                reasons += VehicleWarning.LOW_BATTERY.label
            }

            val value = score.coerceIn(0, 100)
            val level = when {
                value >= 75 -> Severity.OK
                value >= 50 -> Severity.WARNING
                else -> Severity.DANGER
            }
            return HealthScore(value, level, reasons)
        }
    }
}
