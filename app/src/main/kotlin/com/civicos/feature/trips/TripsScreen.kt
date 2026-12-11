package com.civicos.feature.trips

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.common.TimeFormat
import com.civicos.core.database.TripEntity
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.DataSourceBadge
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.MetricTile
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.FuelEconomy
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.UnitFormatter
import com.civicos.data.TripRecorder
import com.civicos.feature.shell.VehicleUiState

@Composable
fun TripsScreen(state: VehicleUiState, viewModel: TripsViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val s = state.snapshot
    val distanceUnit = state.preferences.units.distance
    val economyUnit = UnitFormatter.economyUnit(distanceUnit)
    val trip = state.currentTrip
    val instant = FuelEconomy.instantKmPerLiter(s.speedKmh, s.fuelRateLitersPerHour)
    val idle = s.engineRunning == true && (s.speedKmh ?: 0.0) < FuelEconomy.MIN_SPEED_KMH

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Ahora") { DataSourceBadge(s.source, state.isStale) }
                Spacer(Modifier.height(8.dp))
                when {
                    instant != null -> MetricTile("Instantáneo", UnitFormatter.economy(instant, distanceUnit), unit = economyUnit)
                    idle -> MetricTile("En ralentí", UnitFormatter.decimal(s.fuelRateLitersPerHour, 2), unit = "L/h")
                    else -> MetricTile("Instantáneo", UnitFormatter.NOT_AVAILABLE)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Flujo de combustible: ${UnitFormatter.decimal(s.fuelRateLitersPerHour, 2, " L/h")} · MAF: ${UnitFormatter.decimal(s.mafGramsPerSecond, 1, " g/s")}",
                    style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                )
            }
            CivicCard(Modifier.weight(1.4f).fillMaxHeight()) {
                SectionTitle("Viaje actual")
                Spacer(Modifier.height(8.dp))
                if (trip == null) {
                    Text("Sin viaje en curso. Empieza solo al encender el motor.", style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        MetricTile("Distancia", UnitFormatter.decimal(UnitFormatter.convertDistance(trip.distanceKm, distanceUnit), 1), unit = distanceUnit.symbol)
                        MetricTile("Promedio", UnitFormatter.economy(trip.averageKmPerLiter, distanceUnit), unit = economyUnit)
                        MetricTile("Tiempo", UnitFormatter.duration(state.nowMs - trip.startMs))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Combustible: ${UnitFormatter.decimal(trip.fuelLiters, 2, " L")} · Ralentí: ${UnitFormatter.duration(trip.idleMs)}",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, maxLines = 1,
                    )
                    Text(
                        "Velocidad máxima: ${UnitFormatter.speed(trip.maxSpeedKmh, state.preferences.units.speed)}\u00A0${state.preferences.units.speed.symbol}",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, maxLines = 1,
                    )
                    Spacer(Modifier.height(10.dp))
                    CivicButton("Terminar viaje", onClick = viewModel::finishCurrentTrip, icon = Icons.Outlined.Flag, outlined = true)
                }
            }
            CivicCard(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("Tu consumo")
                Spacer(Modifier.height(8.dp))
                val personalKmPerL = state.personalLitersPer100Km?.let { 100.0 / it }
                MetricTile(
                    "Promedio de tus viajes", UnitFormatter.economy(personalKmPerL, distanceUnit), unit = economyUnit,
                    caption = if (personalKmPerL == null) "Se calcula después de ${TripRecorder.MIN_KM_FOR_PERSONAL.toInt()} km con datos" else null,
                )
                Spacer(Modifier.height(8.dp))
                val range = state.personalLitersPer100Km?.let { RangeEstimator.estimateRangeKm(s.fuelLevelPercent, it, state.preferences.tankLiters) }
                MetricTile("Autonomía con tu consumo", UnitFormatter.distance(range, distanceUnit))
            }
        }

        InfoBanner(
            "El consumo se calcula con el sensor de flujo de aire (MAF) suponiendo mezcla 14.7:1. Es una estimación: compárala con un llenado de tanque para validarla.",
            colors.accent, Icons.Outlined.Info,
        )

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Historial de viajes") {
                if (trips.any { it.simulated }) {
                    CivicButton("Borrar simulados", onClick = viewModel::deleteSimulated, icon = Icons.Outlined.DeleteSweep, outlined = true)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (trips.isEmpty()) {
                Text("Todavía no hay viajes guardados.", style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
            }
            trips.take(MAX_ROWS).forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(color = colors.outline)
                TripRow(t, state, onDelete = { viewModel.delete(t.id) })
            }
        }
    }
}

private const val MAX_ROWS = 50

@Composable
private fun TripRow(trip: TripEntity, state: VehicleUiState, onDelete: () -> Unit) {
    val colors = CivicTheme.colors
    val units = state.preferences.units
    val kmPerL = FuelEconomy.averageKmPerLiter(trip.distanceKm, trip.fuelLiters)
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(230.dp)) {
            Text(TimeFormat.dateTime(trip.startMs), color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(UnitFormatter.duration(trip.endMs - trip.startMs), color = colors.secondaryText, fontSize = 16.sp)
        }
        RowValue("${UnitFormatter.decimal(UnitFormatter.convertDistance(trip.distanceKm, units.distance), 1)} ${units.distance.symbol}", "Distancia")
        RowValue("${UnitFormatter.economy(kmPerL, units.distance)} ${UnitFormatter.economyUnit(units.distance)}", "Promedio")
        RowValue(UnitFormatter.decimal(trip.fuelLiters, 2, " L"), "Combustible")
        RowValue("${UnitFormatter.speed(trip.maxSpeedKmh, units.speed)} ${units.speed.symbol}", "Vel. máx.")
        Spacer(Modifier.weight(1f))
        if (trip.simulated) StatusPill("SIMULADO", colors.warning)
        Spacer(Modifier.width(10.dp))
        Icon(
            Icons.Outlined.DeleteOutline, contentDescription = "Borrar viaje", tint = colors.secondaryText,
            modifier = Modifier.size(44.dp).clickable(onClick = onDelete).padding(8.dp),
        )
    }
}

@Composable
private fun RowValue(value: String, label: String) {
    val colors = CivicTheme.colors
    Column(Modifier.width(150.dp)) {
        Text(value, color = colors.text, fontSize = 20.sp, maxLines = 1)
        Text(label, color = colors.secondaryText, fontSize = 15.sp)
    }
}
