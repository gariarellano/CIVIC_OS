package com.civicos.feature.tires

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CarTopView
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.TirePosition
import com.civicos.core.model.TirePressureSpec
import com.civicos.core.model.TireReading
import com.civicos.core.model.TireStatus
import com.civicos.core.model.TpmsSourceType
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.dashboard.tireColor
import com.civicos.feature.shell.VehicleUiState

@Composable
fun TiresScreen(state: VehicleUiState) {
    val colors = CivicTheme.colors
    val byPos = state.tires.associateBy { it.position }
    fun reading(p: TirePosition) = byPos[p] ?: TireReading(p, null, null, null)
    val spec = TirePressureSpec.CIVIC_2013

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Presión de neumáticos", style = MaterialTheme.typography.titleLarge, color = colors.text, modifier = Modifier.weight(1f))
            StatusPill(
                "FUENTE: " + (state.tpmsSource?.label?.uppercase() ?: "NINGUNA"),
                if (state.tpmsSource == TpmsSourceType.SIMULATOR) colors.warning else colors.secondaryText,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TireCard(reading(TirePosition.FRONT_LEFT), state)
                TireCard(reading(TirePosition.REAR_LEFT), state)
            }
            Box(Modifier.weight(0.6f).heightIn(max = 320.dp), contentAlignment = Alignment.Center) {
                CarTopView(
                    tireColors = TirePosition.entries.map { tireColor(reading(it).status()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TireCard(reading(TirePosition.FRONT_RIGHT), state)
                TireCard(reading(TirePosition.REAR_RIGHT), state)
            }
        }
        Text(
            "Presión recomendada: ${UnitFormatter.pressure(spec.recommendedPsi, state.preferences.units.pressure)} ${state.preferences.units.pressure.symbol} en frío (verifique la etiqueta del marco de la puerta).",
            style = MaterialTheme.typography.labelMedium, color = colors.secondaryText,
        )
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Fuentes TPMS")
            Spacer(Modifier.height(6.dp))
            TpmsSourceType.entries.forEach { source ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(source.label, style = MaterialTheme.typography.bodyMedium, color = colors.text, modifier = Modifier.weight(1f))
                    StatusPill(if (source.implemented) "DISPONIBLE" else "PENDIENTE", if (source.implemented) colors.success else colors.secondaryText)
                }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(6.dp))
            InfoBanner(
                "La lectura de los sensores TPMS originales Honda debe investigarse y verificarse antes de implementarse. Con el adaptador OBD2 real se muestra N/D.",
                colors.primary, Icons.Outlined.Info,
            )
        }
    }
}

@Composable
private fun TireCard(reading: TireReading, state: VehicleUiState) {
    val colors = CivicTheme.colors
    val status = reading.status()
    val color = tireColor(status)
    val units = state.preferences.units
    CivicCard(Modifier.fillMaxWidth(), accent = if (status == TireStatus.NO_DATA) null else color) {
        Text(reading.position.label, style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(UnitFormatter.pressure(reading.pressurePsi, units.pressure), style = MaterialTheme.typography.displayMedium, color = color)
            if (reading.pressurePsi != null) {
                Text(" ${units.pressure.symbol}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier)
            }
        }
        StatusPill(status.label.uppercase(), color)
        Spacer(Modifier.height(6.dp))
        Text("Temperatura: ${UnitFormatter.temperature(reading.temperatureC, units.temperature)}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        Text("Batería sensor: ${reading.sensorBatteryPercent?.let { "$it %" } ?: "N/D"}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        Text("Actualizado: ${TimeFormat.relative(reading.lastUpdatedMs, state.nowMs)}", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
    }
}
