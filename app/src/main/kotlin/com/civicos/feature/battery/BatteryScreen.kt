package com.civicos.feature.battery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.LineChart
import com.civicos.core.designsystem.MetricTile
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.ChargingAssessment
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.VehicleUiState

@Composable
fun BatteryScreen(state: VehicleUiState, viewModel: BatteryViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val history by viewModel.history.collectAsStateWithLifecycle()
    val s = state.snapshot
    val voltage = s.batteryVoltage
    val assessment = BatteryHealthEvaluator.assess(voltage, s.engineRunning)
    val stats = state.battery
    val alertThreshold = state.preferences.lowVoltageAlert

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CivicCard(Modifier.weight(1.3f).fillMaxHeight()) {
                SectionTitle("Voltaje actual")
                Spacer(Modifier.height(6.dp))
                MetricTile(
                    label = if (s.controlModuleVoltage != null) "Medido por el auto" else if (s.adapterVoltage != null) "Medido por el escáner" else "Sin lectura",
                    value = UnitFormatter.decimal(voltage, 2), unit = "V",
                    valueColor = if (voltage == null) colors.secondaryText else colors.severity(assessment.severity),
                )
                Spacer(Modifier.height(8.dp))
                StatusPill(assessment.label, colors.severity(assessment.severity))
                if (assessment == ChargingAssessment.CHARGING_VARIABLE_LOW) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "El Civic 2013 usa carga variable: con poca demanda eléctrica el alternador puede mantener ~12.5 V con el motor encendido. No se considera falla.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                    )
                }
            }
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Sesión actual")
                Spacer(Modifier.height(6.dp))
                Text("Mínimo: ${UnitFormatter.voltage(stats.minVoltage)}", color = colors.text, style = MaterialTheme.typography.bodyLarge)
                Text("Máximo: ${UnitFormatter.voltage(stats.maxVoltage)}", color = colors.text, style = MaterialTheme.typography.bodyLarge)
                Text("Mínimo en arranque: ${UnitFormatter.voltage(stats.crankingMinVoltage)}", color = colors.text, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stats.crankingCapturedAtMs?.let { "Capturado ${TimeFormat.relative(it, state.nowMs)}" }
                        ?: "El valor más bajo del arranque puede escaparse entre lecturas.",
                    style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                )
            }
        }

        if (voltage != null && s.engineRunning != true && voltage < alertThreshold) {
            InfoBanner(
                "Alerta: voltaje en reposo por debajo de ${UnitFormatter.voltage(alertThreshold)}. Revise la batería." +
                    if (s.source.isSimulated) " (simulado)" else "",
                colors.danger, Icons.Outlined.WarningAmber,
            )
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Voltaje de las últimas 24 horas")
            Spacer(Modifier.height(8.dp))
            if (history.size < 2) {
                Text("La gráfica aparece después de unos segundos con el auto conectado.", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            } else {
                LineChart(
                    history.map { it.voltage.toFloat() }, Modifier.fillMaxWidth().height(160.dp),
                    color = colors.accent, minValue = 11f, maxValue = 15.5f,
                    thresholds = listOf(alertThreshold.toFloat() to colors.danger, 15f to colors.danger, 13.2f to colors.success),
                )
                Text(
                    "Desde ${TimeFormat.dateTime(history.first().timestampMs)}" +
                        if (history.any { it.simulated }) ". Incluye DATOS SIMULADOS" else "",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
                Text(
                    "Línea verde: carga correcta (13.2 V). Líneas rojas: voltaje bajo y sobrecarga (15 V).",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
            }
        }
    }
}
