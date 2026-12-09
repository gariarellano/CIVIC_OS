package com.civicos.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.civicos.core.designsystem.ArcGauge
import com.civicos.core.designsystem.CarSideView
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.MetricTile
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.shell.VehicleUiState

/** Panel izquierdo (~40 %): estado del vehículo. */
@Composable
fun VehiclePanel(state: VehicleUiState, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    CivicCard(modifier = modifier, padding = 14.dp) {
        // Encabezado
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Civic LX 2013", style = MaterialTheme.typography.titleLarge, color = colors.text)
                Text("1.8 L R18Z1 · Automático 5 vel.", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
            }
            val (engineText, engineColor) = when (s.engineRunning) {
                true -> "MOTOR ENCENDIDO" to colors.success
                false -> "MOTOR APAGADO" to colors.secondaryText
                null -> "MOTOR N/D" to colors.secondaryText
            }
            StatusPill(engineText, engineColor)
        }

        // Ilustración del vehículo
        Box(Modifier.fillMaxWidth().weight(0.9f), contentAlignment = Alignment.Center) {
            CarSideView(
                modifier = Modifier.fillMaxWidth(),
                doors = s.doors,
                headlightsOn = s.headlightsOn == true,
                engineRunning = s.engineRunning == true,
            )
        }

        // Velocímetro, marcha y tacómetro
        Row(
            Modifier.fillMaxWidth().weight(1.4f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val speedMax = if (units.speed == SpeedUnit.KMH) 200f else 125f
            ArcGauge(
                value = s.speedKmh?.let { UnitFormatter.convertSpeed(it, units.speed).toFloat() },
                maxValue = speedMax,
                valueText = UnitFormatter.speed(s.speedKmh, units.speed),
                unit = units.speed.symbol,
                label = "Velocidad",
                modifier = Modifier.weight(1f),
            )
            GearIndicator(state)
            ArcGauge(
                value = s.rpm?.let { (it / 1000.0).toFloat() },
                maxValue = 8f,
                valueText = s.rpm?.let { String.format(java.util.Locale.US, "%.1f", it / 1000.0) } ?: "N/D",
                unit = "x1000 rpm",
                label = "RPM",
                dangerFrom = 6.8f,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))
        // Métricas compactas
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val coolant = s.coolantTempC
            val coolantColor = when {
                coolant == null -> colors.secondaryText
                coolant >= WarningEvaluator.OVERHEAT_C -> colors.danger
                coolant >= 100 -> colors.warning
                else -> colors.text
            }
            MetricTile(
                "Motor", UnitFormatter.temperature(s.coolantTempC, units.temperature, withSymbol = false),
                unit = units.temperature.symbol, icon = Icons.Outlined.DeviceThermostat, valueColor = coolantColor,
                modifier = Modifier.weight(1f),
            )
            val assessment = BatteryHealthEvaluator.assess(s.batteryVoltage, s.engineRunning)
            MetricTile(
                "Batería", UnitFormatter.decimal(s.batteryVoltage), unit = "V",
                icon = Icons.Outlined.BatteryChargingFull, valueColor = if (s.batteryVoltage == null) colors.secondaryText else colors.severity(assessment.severity),
                modifier = Modifier.weight(1f),
            )
            val fuel = s.fuelLevelPercent
            val fuelColor = when {
                fuel == null -> colors.secondaryText
                fuel <= WarningEvaluator.LOW_FUEL_PERCENT -> colors.danger
                fuel <= 25 -> colors.warning
                else -> colors.text
            }
            MetricTile(
                "Combustible", s.fuelLevelPercent?.let { "${it.toInt()}" } ?: "N/D", unit = "%",
                icon = Icons.Outlined.LocalGasStation, valueColor = fuelColor, modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Autonomía*", UnitFormatter.distance(RangeEstimator.estimateRangeKm(s.fuelLevelPercent), units.distance).substringBefore(" "),
                unit = units.distance.symbol, icon = Icons.Outlined.Route, modifier = Modifier.weight(1f),
            )
        }

        // Advertencias
        if (state.warnings.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.warnings.take(3).forEach { StatusPill(it.label, colors.warning, icon = Icons.Outlined.WarningAmber) }
            }
        }
    }
}

@Composable
private fun GearIndicator(state: VehicleUiState) {
    val colors = CivicTheme.colors
    val gear = state.snapshot.gear
    Column(
        Modifier.padding(horizontal = 6.dp).width(44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("MARCHA", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.clip(RoundedCornerShape(10.dp)).background(colors.cardElevated).padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                gear?.label ?: "N/D",
                style = if (gear != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.labelMedium,
                color = if (gear != null) colors.primary else colors.secondaryText,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
