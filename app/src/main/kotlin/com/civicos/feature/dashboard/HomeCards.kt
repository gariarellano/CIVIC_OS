package com.civicos.feature.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.shell.VehicleUiState
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.InstalledApp

/** Tarjeta protagonista del Modo Sport: enciende el turbo simulado o abre su tablero. */
@Composable
fun SportCard(sportOn: Boolean, onSportChange: (Boolean) -> Unit, onOpenDashboard: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val red = CivicPalette.Primary
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (sportOn) Modifier.shadow(20.dp, shape, ambientColor = red, spotColor = red) else Modifier)
            .clip(shape)
            .background(Color(0xFF16080B))
            .border(if (sportOn) 2.dp else 1.dp, red.copy(alpha = if (sportOn) 0.9f else 0.4f), shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("MODO ") }
                    withStyle(SpanStyle(color = red)) { append("SPORT") }
                },
                fontSize = 28.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, letterSpacing = 2.sp,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.Speed, null, tint = red, modifier = Modifier.size(34.dp))
        }
        Text(
            "Turbo simulado con silbido y blow-off, luces de cambio y 0 a 100.",
            color = Color(0xFFD9B8BC), fontSize = 16.sp, maxLines = 2,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (sportOn) red else Color(0xFF2E0E13))
                    .clickable { onSportChange(!sportOn) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (sportOn) "SPORT ACTIVO" else "ACTIVAR SPORT",
                    color = if (sportOn) Color.White else Color(0xFFFFD6DA),
                    fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                )
            }
            Row(
                Modifier
                    .height(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, red.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenDashboard)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tablero", color = Color(0xFFFFD6DA), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Outlined.ChevronRight, null, tint = Color(0xFFFFD6DA), modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Estado del auto en tres datos: autonomía, temperatura del motor y voltaje. */
@Composable
fun VehicleStatusCard(state: VehicleUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    val ok = state.warnings.isEmpty()
    CivicCard(modifier, onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ESTADO DEL AUTO", color = colors.secondaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            Icon(
                if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ReportProblem, null,
                tint = if (ok) colors.success else colors.warning, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (ok) "Todo bien" else "Revisar", color = if (ok) colors.success else colors.warning, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val personal = state.personalLitersPer100Km
            val tank = state.preferences.tankLiters
            val range = if (personal != null) RangeEstimator.estimateRangeKm(s.fuelLevelPercent, personal, tank)
            else RangeEstimator.estimateRangeKm(s.fuelLevelPercent, tankLiters = tank)
            StatusTile(
                Icons.Outlined.LocalGasStation, UnitFormatter.distance(range, units.distance),
                UnitFormatter.percent(s.fuelLevelPercent), colors.text, Modifier.weight(1f),
            )
            val coolant = s.coolantTempC
            StatusTile(
                Icons.Outlined.DeviceThermostat, UnitFormatter.temperature(coolant, units.temperature), "Motor",
                when {
                    coolant == null -> colors.secondaryText
                    coolant >= WarningEvaluator.OVERHEAT_C -> colors.danger
                    coolant >= 100 -> colors.warning
                    else -> colors.text
                },
                Modifier.weight(1f),
            )
            val v = s.batteryVoltage
            val assessment = BatteryHealthEvaluator.assess(v, s.engineRunning)
            StatusTile(
                Icons.Outlined.BatteryChargingFull, UnitFormatter.voltage(v), "Batería",
                if (v == null) colors.secondaryText else colors.severity(assessment.severity), Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatusTile(icon: ImageVector, value: String, caption: String, valueColor: Color, modifier: Modifier) {
    val colors = CivicTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(colors.cardElevated).padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(icon, null, tint = colors.secondaryText, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Clip)
        Text(caption, color = colors.secondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Apps favoritas (antes el dock). Mantén presionado un acceso para cambiar su app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesCard(
    shortcuts: List<DockShortcut>,
    iconFor: (DockShortcut) -> InstalledApp?,
    onOpen: (DockShortcut) -> Unit,
    onLongPress: (DockShortcut) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CivicTheme.colors
    CivicCard(modifier, padding = 14.dp) {
        Text("FAVORITOS", color = colors.secondaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            shortcuts.forEach { shortcut ->
                val app = iconFor(shortcut)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(onClick = { onOpen(shortcut) }, onLongClick = { onLongPress(shortcut) })
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(58.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (app?.icon != null) Color.Transparent else colors.cardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bitmap = app?.icon
                        if (bitmap != null) {
                            Image(bitmap, contentDescription = shortcut.label, modifier = Modifier.size(58.dp))
                        } else {
                            Icon(shortcut.fallbackIcon, contentDescription = shortcut.label, tint = colors.text, modifier = Modifier.size(32.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        shortcut.label, color = colors.text, fontSize = 14.sp, lineHeight = 16.sp,
                        maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * Luces de cambio: 16 segmentos que se encienden con las RPM (verde, ámbar y rojo
 * cerca del corte). Sin RPM se quedan apagadas.
 */
@Composable
fun ShiftLights(rpm: Double?, modifier: Modifier = Modifier, redlineRpm: Double = 6_800.0) {
    val colors = CivicTheme.colors
    val segments = 16
    val lit = rpm?.let { ((it / redlineRpm) * segments).toInt().coerceIn(0, segments) } ?: 0
    Row(modifier.height(10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(segments) { i ->
            val on = i < lit
            val c = when {
                i < 10 -> colors.success
                i < 13 -> colors.warning
                else -> CivicPalette.Primary
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                    .background(if (on) c else colors.outline.copy(alpha = 0.6f)),
            )
        }
    }
}
