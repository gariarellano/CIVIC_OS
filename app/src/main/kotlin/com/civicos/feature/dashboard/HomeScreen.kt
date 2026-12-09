package com.civicos.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.TireRepair
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.designsystem.MetricTile
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusDot
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.TirePosition
import com.civicos.core.model.TireStatus
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.VehicleTab
import com.civicos.feature.shell.VehicleUiState

/** Área dinámica de inicio (~60 %). */
@Composable
fun HomeScreen(
    state: VehicleUiState,
    onOpenVehicleTab: (VehicleTab) -> Unit,
    onOpenObd: () -> Unit,
    onOpenDeveloper: () -> Unit,
) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Temperaturas
            CivicCard(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) }) {
                SectionTitle("Temperatura del motor")
                Spacer(Modifier.height(8.dp))
                val coolant = s.coolantTempC
                val color = when {
                    coolant == null -> colors.secondaryText
                    coolant >= 110 -> colors.danger
                    coolant >= 100 -> colors.warning
                    coolant < 60 -> colors.primary
                    else -> colors.success
                }
                MetricTile("Refrigerante", UnitFormatter.temperature(coolant, units.temperature), valueColor = color)
                Spacer(Modifier.height(8.dp))
                LinearMeter(coolant?.let { ((it - 40) / 90).toFloat() }, color)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Aceite ${UnitFormatter.temperature(s.oilTempC, units.temperature)} · Admisión ${UnitFormatter.temperature(s.intakeAirTempC, units.temperature)}",
                    style = MaterialTheme.typography.labelMedium, color = colors.secondaryText,
                )
            }
            // Batería
            CivicCard(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpenVehicleTab(VehicleTab.BATTERY) }) {
                SectionTitle("Batería")
                Spacer(Modifier.height(8.dp))
                val assessment = BatteryHealthEvaluator.assess(s.batteryVoltage, s.engineRunning)
                MetricTile(
                    "Voltaje", UnitFormatter.decimal(s.batteryVoltage), unit = "V",
                    valueColor = if (s.batteryVoltage == null) colors.secondaryText else colors.severity(assessment.severity),
                )
                Spacer(Modifier.height(8.dp))
                Text(assessment.label, style = MaterialTheme.typography.bodyMedium, color = colors.severity(assessment.severity))
                Text(
                    if (s.controlModuleVoltage != null) "Fuente: módulo de control (0142)" else if (s.adapterVoltage != null) "Fuente: adaptador (ATRV)" else "Fuente: N/D",
                    style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                )
            }
            // Combustible
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Combustible")
                Spacer(Modifier.height(8.dp))
                val fuel = s.fuelLevelPercent
                MetricTile("Nivel", UnitFormatter.percent(fuel), valueColor = if (fuel == null) colors.secondaryText else colors.text)
                Spacer(Modifier.height(8.dp))
                LinearMeter(fuel?.let { (it / 100).toFloat() }, if ((fuel ?: 100.0) <= 12) colors.danger else colors.primary)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Autonomía estimada: ${UnitFormatter.distance(RangeEstimator.estimateRangeKm(fuel), units.distance)}",
                    style = MaterialTheme.typography.labelMedium, color = colors.secondaryText,
                )
                Text(
                    "Consumo: ${UnitFormatter.decimal(s.fuelRateLitersPerHour, 1, " L/h")} (estimado)",
                    style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                )
            }
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Neumáticos
            CivicCard(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpenVehicleTab(VehicleTab.TIRES) }) {
                SectionTitle("Neumáticos") {
                    StatusPill(state.tpmsSource?.label ?: "SIN FUENTE", if (state.tpmsSource == null) colors.secondaryText else colors.warning)
                }
                Spacer(Modifier.height(8.dp))
                val byPos = state.tires.associateBy { it.position }
                listOf(
                    TirePosition.FRONT_LEFT to TirePosition.FRONT_RIGHT,
                    TirePosition.REAR_LEFT to TirePosition.REAR_RIGHT,
                ).forEach { (left, right) ->
                    Row(Modifier.fillMaxWidth()) {
                        listOf(left, right).forEach { pos ->
                            val reading = byPos[pos]
                            val status = reading?.status() ?: TireStatus.NO_DATA
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(tireColor(status))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${pos.shortLabel} ${UnitFormatter.pressure(reading?.pressurePsi, units.pressure)}",
                                    style = MaterialTheme.typography.titleMedium, color = colors.text,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(units.pressure.symbol, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
            }
            // Salud
            CivicCard(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) }) {
                SectionTitle("Salud del vehículo")
                Spacer(Modifier.height(8.dp))
                val mil = s.checkEngineOn
                val (text, color) = when (mil) {
                    true -> "Check Engine encendido" to colors.danger
                    false -> "Sin Check Engine" to colors.success
                    null -> "Check Engine N/D" to colors.secondaryText
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Outlined.HealthAndSafety, null, tint = color)
                    Spacer(Modifier.width(8.dp))
                    Text(text, style = MaterialTheme.typography.titleMedium, color = color)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Códigos reportados: ${s.reportedDtcCount?.toString() ?: "N/D"}",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
                Text(
                    if (state.warnings.isEmpty()) "Sin advertencias activas" else "${state.warnings.size} advertencia(s) activa(s)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.warnings.isEmpty()) colors.secondaryText else colors.warning,
                )
            }
            // Conexión
            CivicCard(Modifier.weight(1f).fillMaxHeight(), onClick = onOpenObd) {
                SectionTitle("Conexión OBD2")
                Spacer(Modifier.height(8.dp))
                Text(connectionLabel(state.connection), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Text(
                    "Última actualización: ${TimeFormat.relative(s.timestampMs, state.nowMs)}",
                    style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(8.dp))
                CivicButton("Administrar", onClick = onOpenObd, icon = Icons.Outlined.Bluetooth, outlined = true, modifier = Modifier.fillMaxWidth())
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CivicButton("Simulador / desarrollador", onClick = onOpenDeveloper, icon = Icons.Outlined.DeveloperMode, outlined = true, modifier = Modifier.weight(1f))
            CivicButton("Presión de neumáticos", onClick = { onOpenVehicleTab(VehicleTab.TIRES) }, icon = Icons.Outlined.TireRepair, outlined = true, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun tireColor(status: TireStatus) = when (status) {
    TireStatus.OK -> CivicTheme.colors.success
    TireStatus.LOW, TireStatus.HIGH -> CivicTheme.colors.warning
    TireStatus.CRITICAL -> CivicTheme.colors.danger
    TireStatus.NO_DATA -> CivicTheme.colors.secondaryText
}

fun connectionLabel(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> "Conectado · ${state.description}" + (state.protocol?.let { " · $it" } ?: "")
    is ConnectionState.Connecting -> "Conectando a ${state.target} (intento ${state.attempt})"
    is ConnectionState.Initializing -> "Inicializando: ${state.step}"
    is ConnectionState.Reconnecting -> "Reconectando en ${state.nextRetryMs / 1000} s (intento ${state.attempt})"
    is ConnectionState.Failed -> "Error: ${state.reason}"
    ConnectionState.Disconnected -> "Desconectado"
}
