package com.civicos.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.R
import com.civicos.core.designsystem.ArcGauge
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.FuelEconomy
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.SpeedUnit
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.shell.VehicleTab
import com.civicos.feature.shell.VehicleUiState
import com.civicos.launcher.LauncherViewModel
import com.civicos.media.NowPlayingCard
import java.util.Locale

/** Pantalla de inicio (diseño negro/rojo con la foto real del vehículo). */
@Composable
fun HomeScreen(
    state: VehicleUiState,
    launcher: LauncherViewModel,
    onOpenVehicleTab: (VehicleTab) -> Unit,
    onOpenNavigation: () -> Unit,
) {
    val nowPlaying by launcher.nowPlaying.collectAsStateWithLifecycle()
    val hasMediaPermission by launcher.hasMediaPermission.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroCluster(state, Modifier.weight(1f).fillMaxHeight())
            StatColumn(state, onOpenVehicleTab, Modifier.width(300.dp).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().height(176.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NowPlayingCard(
                nowPlaying = nowPlaying,
                hasPermission = hasMediaPermission,
                onRequestPermission = launcher::openMediaPermission,
                onPlayPause = launcher::playPause,
                onNext = launcher::next,
                onPrevious = launcher::previous,
                onOpenSource = launcher::openMediaSource,
                modifier = Modifier.weight(1.35f).fillMaxHeight(),
            )
            ConsumptionCard(state, onClick = { onOpenVehicleTab(VehicleTab.TRIPS) }, modifier = Modifier.weight(1f).fillMaxHeight())
            MapCard(onClick = onOpenNavigation, modifier = Modifier.width(300.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun HeroCluster(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    Box(modifier) {
        // Resplandor rojo y piso reflejante (dibujo estático: barato para el GPU).
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(colors.primary.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.86f), radius = size.width * 0.42f,
                ),
            )
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, colors.primary.copy(alpha = 0.6f), Color.Transparent)),
                Offset(size.width * 0.15f, size.height * 0.80f), Offset(size.width * 0.85f, size.height * 0.80f), strokeWidth = 2f,
            )
        }
        Image(
            painter = painterResource(R.drawable.civic_hero),
            contentDescription = "Honda Civic 2013 negro",
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.66f).padding(top = 8.dp),
        )
        GaugeBubble(Modifier.align(Alignment.CenterStart)) {
            val speedMax = if (units.speed == SpeedUnit.KMH) 200f else 125f
            ArcGauge(
                value = s.speedKmh?.let { UnitFormatter.convertSpeed(it, units.speed).toFloat() },
                maxValue = speedMax,
                valueText = UnitFormatter.speed(s.speedKmh, units.speed),
                unit = units.speed.symbol,
                label = "Velocidad",
                modifier = Modifier.size(230.dp),
            )
            GearBadge(state, Modifier.align(Alignment.BottomCenter).offset(y = 6.dp))
        }
        GaugeBubble(Modifier.align(Alignment.CenterEnd)) {
            ArcGauge(
                value = s.rpm?.let { (it / 1000.0).toFloat() },
                maxValue = 8f,
                valueText = s.rpm?.let { String.format(Locale.US, "%.1f", it / 1000.0) } ?: "N/D",
                unit = "x1000 rpm",
                label = "RPM",
                dangerFrom = 6.8f,
                modifier = Modifier.size(230.dp),
            )
        }
        val warning = state.warnings.firstOrNull()
        if (warning != null) {
            Box(
                Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(50)).background(colors.warning.copy(alpha = 0.18f))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text("⚠ ${warning.label}" + if (s.source.isSimulated) " (simulado)" else "", color = colors.warning, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GaugeBubble(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .size(240.dp)
            .background(Brush.radialGradient(listOf(Color(0xE6050506), Color(0x99050506), Color.Transparent))),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun GearBadge(state: VehicleUiState, modifier: Modifier) {
    val colors = CivicTheme.colors
    val gear = state.snapshot.gear
    Box(
        modifier.size(56.dp).clip(CircleShape).background(colors.card),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            gear?.label ?: "N/D",
            color = if (gear != null) colors.primary else colors.secondaryText,
            fontSize = if (gear != null) 30.sp else 16.sp,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun StatColumn(state: VehicleUiState, onOpenVehicleTab: (VehicleTab) -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Con tus viajes registrados se usa tu consumo real; si no, el nominal del Civic 2013.
        val personal = state.personalLitersPer100Km
        val range = if (personal != null) RangeEstimator.estimateRangeKm(s.fuelLevelPercent, personal) else RangeEstimator.estimateRangeKm(s.fuelLevelPercent)
        StatCard(
            Icons.Outlined.Route, if (personal != null) "Autonomía (tu consumo)" else "Autonomía (estimada)",
            UnitFormatter.distance(range, units.distance), Modifier.weight(1f),
        ) { onOpenVehicleTab(VehicleTab.TRIPS) }
        val fuel = s.fuelLevelPercent
        StatCard(
            Icons.Outlined.LocalGasStation, "Nivel de combustible", UnitFormatter.percent(fuel), Modifier.weight(1f),
            meter = fuel?.let { (it / 100).toFloat() },
            meterColor = if ((fuel ?: 100.0) <= WarningEvaluator.LOW_FUEL_PERCENT) colors.danger else colors.success,
        ) { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) }
        val coolant = s.coolantTempC
        StatCard(
            Icons.Outlined.DeviceThermostat, "Temp. motor", UnitFormatter.temperature(coolant, units.temperature), Modifier.weight(1f),
            valueColor = when {
                coolant == null -> colors.secondaryText
                coolant >= WarningEvaluator.OVERHEAT_C -> colors.danger
                coolant >= 100 -> colors.warning
                else -> colors.text
            },
        ) { onOpenVehicleTab(VehicleTab.DIAGNOSTICS) }
        val v = s.batteryVoltage
        val assessment = BatteryHealthEvaluator.assess(v, s.engineRunning)
        StatCard(
            Icons.Outlined.BatteryChargingFull, "Voltaje", UnitFormatter.voltage(v), Modifier.weight(1f),
            valueColor = if (v == null) colors.secondaryText else colors.severity(assessment.severity),
        ) { onOpenVehicleTab(VehicleTab.BATTERY) }
    }
}

@Composable
private fun StatCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier,
    valueColor: Color = CivicTheme.colors.text,
    meter: Float? = null,
    meterColor: Color = CivicTheme.colors.success,
    onClick: () -> Unit,
) {
    val colors = CivicTheme.colors
    CivicCard(modifier.fillMaxWidth(), onClick = onClick, padding = 12.dp) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = colors.text.copy(alpha = 0.9f), modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = colors.secondaryText, fontSize = 16.sp, maxLines = 1)
                Text(value, color = valueColor, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (meter != null) {
                    Spacer(Modifier.height(4.dp))
                    LinearMeter(meter, meterColor, height = 6.dp)
                }
            }
        }
    }
}

@Composable
private fun ConsumptionCard(state: VehicleUiState, onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val distanceUnit = state.preferences.units.distance
    val economyUnit = UnitFormatter.economyUnit(distanceUnit)
    val instant = FuelEconomy.instantKmPerLiter(s.speedKmh, s.fuelRateLitersPerHour)
    val idle = s.engineRunning == true && (s.speedKmh ?: 0.0) < FuelEconomy.MIN_SPEED_KMH
    val trip = state.currentTrip
    CivicCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalGasStation, null, tint = colors.primary, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Text("Consumo", color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (s.source.isSimulated) Text("SIMULADO", color = colors.warning, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            val (value, unit) = when {
                instant != null -> UnitFormatter.economy(instant, distanceUnit) to economyUnit
                idle -> UnitFormatter.decimal(s.fuelRateLitersPerHour, 1) to "L/h"
                else -> UnitFormatter.NOT_AVAILABLE to ""
            }
            Text(value, color = if (value == UnitFormatter.NOT_AVAILABLE) colors.secondaryText else colors.text, fontSize = 46.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(if (idle && instant == null) "$unit · ralentí" else unit, color = colors.secondaryText, fontSize = 18.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            if (trip == null) "Sin viaje en curso"
            else "Viaje: ${UnitFormatter.decimal(UnitFormatter.convertDistance(trip.distanceKm, distanceUnit), 1)} ${distanceUnit.symbol} · " +
                "prom. ${UnitFormatter.economy(trip.averageKmPerLiter, distanceUnit)} $economyUnit",
            color = colors.secondaryText, fontSize = 16.sp, maxLines = 1,
        )
    }
}

@Composable
private fun MapCard(onClick: () -> Unit, modifier: Modifier) {
    val colors = CivicTheme.colors
    CivicCard(modifier, onClick = onClick, padding = 0.dp) {
        Box(Modifier.fillMaxSize()) {
            // Fondo decorativo tipo mapa (no representa una ubicación real).
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0xFF0E1A22))
                val road = Color(0xFF1F3440)
                for (i in 1..6) {
                    val x = size.width * i / 7f
                    drawLine(road, Offset(x, 0f), Offset(x - 60f, size.height), strokeWidth = 3f)
                }
                for (i in 1..3) {
                    val y = size.height * i / 4f
                    drawLine(road, Offset(0f, y), Offset(size.width, y + 30f), strokeWidth = 3f)
                }
                drawLine(colors.accent.copy(alpha = 0.8f), Offset(size.width * 0.3f, size.height), Offset(size.width * 0.85f, size.height * 0.1f), strokeWidth = 6f)
            }
            Row(
                Modifier.align(Alignment.TopStart).padding(14.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xCC0B0C0F)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Navigation, null, tint = colors.accent, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Navegación", color = colors.text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text("Toca para abrir", color = colors.secondaryText, fontSize = 15.sp)
                }
            }
        }
    }
}

fun connectionLabel(state: ConnectionState): String = when (state) {
    is ConnectionState.Connected -> "Conectado · ${state.description}" + (state.protocol?.let { " · $it" } ?: "")
    is ConnectionState.Connecting -> "Conectando a ${state.target} (intento ${state.attempt})"
    is ConnectionState.Initializing -> "Inicializando: ${state.step}"
    is ConnectionState.Reconnecting -> "Reconectando en ${state.nextRetryMs / 1000} s (intento ${state.attempt})"
    is ConnectionState.Failed -> "Error: ${state.reason}"
    ConnectionState.Disconnected -> "Desconectado"
}
