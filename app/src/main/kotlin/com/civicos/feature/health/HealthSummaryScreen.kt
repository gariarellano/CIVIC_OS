package com.civicos.feature.health

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.HealthScore
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.Severity
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.HealthTab
import com.civicos.feature.shell.VehicleUiState

/**
 * Resumen de Salud del auto: un puntaje de 0 a 100 y cuatro tarjetas que llevan
 * a su pestaña. Sólo usa datos que Civic OS ya tiene; lo que falta sale N/D.
 */
@Composable
fun HealthSummaryScreen(state: VehicleUiState, onOpenTab: (HealthTab) -> Unit) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val units = state.preferences.units
    val charging = BatteryHealthEvaluator.assess(s.batteryVoltage, s.engineRunning)
    val score = HealthScore.evaluate(s, state.warnings, charging, state.nextService?.level)
    val scoreColor = if (score.value == null) colors.secondaryText else colors.severity(score.level)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CivicCard(Modifier.width(350.dp).fillMaxHeight(), padding = 20.dp) {
            Text("SALUD DEL AUTO", color = colors.secondaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(220.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                ScoreRing(score.value, scoreColor, Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(score.value?.toString() ?: UnitFormatter.NOT_AVAILABLE, color = colors.text, fontSize = 72.sp, fontWeight = FontWeight.Black)
                    Text(score.label, color = scoreColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(10.dp))
            val summary = when {
                score.value == null -> "Conecta el OBD2 o activa el simulador para calcular el puntaje."
                score.reasons.isEmpty() -> "Sin alertas, códigos ni servicios pendientes."
                else -> score.reasons.take(3).joinToString("\n")
            }
            Text(
                summary, color = colors.secondaryText, fontSize = 18.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(), maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            if (s.source.isSimulated) {
                Text("DATOS SIMULADOS", color = colors.warning, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(6.dp))
            }
            CivicButton("Ver códigos de falla", onClick = { onOpenTab(HealthTab.CODES) }, modifier = Modifier.fillMaxWidth())
        }

        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Alertas y códigos
                val codes = s.reportedDtcCount
                val alertCount = state.warnings.size
                SummaryCard(
                    "Alertas y códigos", Icons.Outlined.ReportProblem,
                    status = if (alertCount == 0 && (codes ?: 0) == 0) "Todo bien" else "Revisar",
                    statusColor = if (alertCount == 0 && (codes ?: 0) == 0) colors.success else colors.warning,
                    onClick = { onOpenTab(HealthTab.CODES) }, modifier = Modifier.weight(1f),
                ) {
                    BigValue(if (alertCount == 0) "Sin alertas" else "$alertCount alerta(s)")
                    Text(
                        "Códigos reportados por la ECU: " + (codes?.toString() ?: UnitFormatter.NOT_AVAILABLE),
                        color = colors.secondaryText, fontSize = 17.sp,
                    )
                    state.warnings.take(2).forEach { w ->
                        Text("• ${w.label}", color = colors.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // Batería
                val v = s.batteryVoltage
                SummaryCard(
                    "Batería", Icons.Outlined.BatteryChargingFull,
                    status = when {
                        v == null -> "N/D"
                        charging.severity == Severity.DANGER -> "Falla"
                        charging.severity == Severity.WARNING -> "Revisar"
                        else -> "Normal"
                    },
                    statusColor = if (v == null) colors.secondaryText else colors.severity(charging.severity),
                    onClick = { onOpenTab(HealthTab.BATTERY) }, modifier = Modifier.weight(1f),
                ) {
                    BigValue(UnitFormatter.voltage(v), color = if (v == null) colors.secondaryText else colors.severity(charging.severity))
                    Text(charging.label, color = colors.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val b = state.battery
                    Text(
                        "Mín. ${UnitFormatter.voltage(b.minVoltage)} · máx. ${UnitFormatter.voltage(b.maxVoltage)}",
                        color = colors.secondaryText, fontSize = 17.sp,
                    )
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Mantenimiento
                val next = state.nextService
                val tint = when (next?.level) {
                    MaintenanceLevel.DUE -> colors.danger
                    MaintenanceLevel.SOON -> colors.warning
                    MaintenanceLevel.OK -> colors.success
                    else -> colors.secondaryText
                }
                SummaryCard(
                    "Mantenimiento", Icons.Outlined.Build,
                    status = when (next?.level) {
                        MaintenanceLevel.DUE -> "Ya toca"
                        MaintenanceLevel.SOON -> "Pronto"
                        MaintenanceLevel.OK -> "Al día"
                        else -> "Sin registros"
                    },
                    statusColor = tint,
                    onClick = { onOpenTab(HealthTab.MAINTENANCE) }, modifier = Modifier.weight(1f),
                ) {
                    if (next == null) {
                        BigValue("Sin registros", color = colors.secondaryText)
                        Text("Captura tu último servicio para recibir avisos.", color = colors.secondaryText, fontSize = 17.sp)
                    } else {
                        Text(next.item.label, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(next.reminderText(), color = colors.secondaryText, fontSize = 17.sp, maxLines = 2)
                        Spacer(Modifier.height(4.dp))
                        LinearMeter(next.usedFraction?.toFloat(), tint, height = 8.dp)
                    }
                }
                // Temperaturas
                val temp = units.temperature
                SummaryCard(
                    "Temperaturas", Icons.Outlined.DeviceThermostat,
                    status = if (s.coolantTempC == null) "N/D" else if ((s.coolantTempC ?: 0.0) >= 105) "Alta" else "Normal",
                    statusColor = when {
                        s.coolantTempC == null -> colors.secondaryText
                        (s.coolantTempC ?: 0.0) >= 105 -> colors.danger
                        else -> colors.success
                    },
                    onClick = { onOpenTab(HealthTab.CODES) }, modifier = Modifier.weight(1f),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TempTile("Motor", UnitFormatter.temperature(s.coolantTempC, temp), Modifier.weight(1f))
                        TempTile("Admisión", UnitFormatter.temperature(s.intakeAirTempC, temp), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TempTile("Aceite", UnitFormatter.temperature(s.oilTempC, temp), Modifier.weight(1f))
                        TempTile("Exterior", UnitFormatter.temperature(s.outsideTempC, temp), Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreRing(value: Int?, color: Color, modifier: Modifier) {
    val track = CivicTheme.colors.outline
    val fraction by animateFloatAsState((value ?: 0) / 100f, tween(700), label = "score")
    Canvas(modifier) {
        val stroke = 18.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (value != null) {
            drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    icon: ImageVector,
    status: String,
    statusColor: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CivicTheme.colors
    CivicCard(modifier.fillMaxHeight(), onClick = onClick, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = colors.secondaryText, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(10.dp))
            Text(status, color = statusColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun BigValue(text: String, color: Color = CivicTheme.colors.text) {
    Text(text, color = color, fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
private fun TempTile(label: String, value: String, modifier: Modifier) {
    val colors = CivicTheme.colors
    Column(modifier) {
        Text(label, color = colors.secondaryText, fontSize = 15.sp)
        Text(value, color = if (value == UnitFormatter.NOT_AVAILABLE) colors.secondaryText else colors.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
