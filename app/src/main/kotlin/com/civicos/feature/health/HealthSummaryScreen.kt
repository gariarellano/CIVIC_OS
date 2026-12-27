package com.civicos.feature.health

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.designsystem.SweepArch
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.model.BatteryHealthEvaluator
import com.civicos.core.model.HealthScore
import com.civicos.core.model.HondaReading
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.ModuleReadStatus
import com.civicos.core.model.UnitFormatter
import com.civicos.core.model.WarningEvaluator
import com.civicos.feature.shell.HealthTab
import com.civicos.feature.shell.VehicleUiState

/**
 * Resumen de Salud del auto: el puntaje a la izquierda y, a la derecha, un renglón por
 * sistema que lleva a su pestaña. Sólo usa datos reales de la fuente; lo que falta sale N/D.
 */
@Composable
fun HealthSummaryScreen(state: VehicleUiState, onOpenTab: (HealthTab) -> Unit) {
    val colors = CivicTheme.colors
    val s = state.snapshot
    val temp = state.preferences.units.temperature
    val charging = BatteryHealthEvaluator.assess(s.batteryVoltage, s.engineRunning)
    val dtc = state.lastDtc?.takeIf { it.source == s.source }
    val airbag = dtc?.airbagCodes.orEmpty()
    val score = HealthScore.evaluate(s, state.warnings, charging, state.nextService?.level, airbagCodes = airbag.size)
    val scoreColor = if (score.value == null) colors.secondaryText else colors.severity(score.level)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(360.dp).fillMaxHeight()) {
            Box(Modifier.fillMaxWidth().height(180.dp)) {
                SweepArch(
                    fraction = score.value?.let { it / 100f }, marks = emptyList(), color = scoreColor, segments = 40, thickness = 0.6f,
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    score.value?.toString() ?: UnitFormatter.NOT_AVAILABLE,
                    color = if (score.value == null) colors.secondaryText else colors.text,
                    style = figureStyle(if (score.value == null) 72.sp else 108.sp),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            Text(
                score.label, color = scoreColor, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Spacer(Modifier.height(14.dp))
            val reasons = when {
                score.value == null -> listOf("Conecta el escáner para calcular el puntaje.")
                score.reasons.isEmpty() -> listOfNotNull(
                    "Sin alertas en lo que reporta el motor.",
                    // El puntaje no incluye lo que todavía no se lee.
                    "Falta revisar las bolsas de aire: toca Revisar códigos.".takeIf { dtc?.airbagStatus != ModuleReadStatus.OK },
                )
                else -> score.reasons.take(3)
            }
            reasons.forEach {
                Text(it, color = colors.text, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp))
            }
            Spacer(Modifier.weight(1f))
            if (s.source.isSimulated) {
                StatusPill("DATOS SIMULADOS", colors.warning)
                Spacer(Modifier.height(10.dp))
            }
            CivicButton("Revisar códigos", onClick = { onOpenTab(HealthTab.CODES) }, modifier = Modifier.fillMaxWidth())
        }

        Column(Modifier.weight(1f).fillMaxHeight().clip(CardShape).background(colors.card)) {
            // Motor: Check Engine
            val codes = s.reportedDtcCount
            SystemRow(
                "Motor", "Check Engine",
                value = when (s.checkEngineOn) {
                    true -> if (codes != null && codes > 0) "Encendido, $codes ${if (codes == 1) "código" else "códigos"}" else "Encendido"
                    false -> "Apagado"
                    null -> UnitFormatter.NOT_AVAILABLE
                },
                color = when (s.checkEngineOn) { true -> colors.danger; false -> colors.success; null -> colors.secondaryText },
            ) { onOpenTab(HealthTab.CODES) }
            RowDivider()
            // Bolsas de aire
            val (airbagText, airbagColor) = when {
                airbag.any { it.activeNow == true } -> "Falla presente" to colors.danger
                airbag.isNotEmpty() -> "Código guardado" to colors.warning
                dtc == null || dtc.airbagStatus == ModuleReadStatus.NOT_READ -> "Sin revisar" to colors.secondaryText
                dtc.airbagStatus == ModuleReadStatus.OK -> "Sin códigos" to colors.success
                else -> "No se pudo leer" to colors.warning
            }
            SystemRow("Bolsas de aire", airbag.firstOrNull()?.displayCode ?: "Sistema SRS", airbagText, airbagColor) { onOpenTab(HealthTab.CODES) }
            RowDivider()
            // Batería
            val v = s.batteryVoltage
            SystemRow(
                "Batería", if (v == null) "Sistema de carga" else charging.label, UnitFormatter.voltage(v),
                if (v == null) colors.secondaryText else colors.severity(charging.severity),
            ) { onOpenTab(HealthTab.BATTERY) }
            RowDivider()
            // Temperaturas
            Row(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val coolant = s.coolantTempC
                TempTile(
                    "Motor", UnitFormatter.temperature(coolant, temp),
                    if (coolant != null && coolant >= WarningEvaluator.OVERHEAT_C) colors.danger else colors.text,
                )
                TempTile(s.agedReadings[HondaReading.TRANSMISSION_TEMP]?.let { "Transmisión, hace $it s" } ?: "Transmisión", UnitFormatter.temperature(s.transmissionTempC, temp))
                TempTile("Admisión", UnitFormatter.temperature(s.intakeAirTempC, temp))
                TempTile("Exterior", UnitFormatter.temperature(s.outsideTempC, temp))
            }
            RowDivider()
            // Mantenimiento
            val next = state.nextService
            SystemRow(
                "Mantenimiento", next?.item?.label ?: "Captura tu último servicio para recibir avisos",
                when (next?.level) {
                    MaintenanceLevel.DUE -> "Ya toca"
                    MaintenanceLevel.SOON -> "Pronto"
                    MaintenanceLevel.OK -> "Al día"
                    else -> "Sin registros"
                },
                when (next?.level) {
                    MaintenanceLevel.DUE -> colors.danger
                    MaintenanceLevel.SOON -> colors.warning
                    MaintenanceLevel.OK -> colors.success
                    else -> colors.secondaryText
                },
            ) { onOpenTab(HealthTab.MAINTENANCE) }
        }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = CivicTheme.colors.background, thickness = 2.dp)

@Composable
private fun ColumnScope.SystemRow(title: String, detail: String, value: String, color: Color, onClick: () -> Unit) {
    val colors = CivicTheme.colors
    Row(
        Modifier.fillMaxWidth().weight(1f).clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(detail, color = colors.secondaryText, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(value, color = color, style = figureStyle(32.sp), maxLines = 1)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.secondaryText, modifier = Modifier.padding(start = 10.dp).size(30.dp))
    }
}

@Composable
private fun RowScope.TempTile(label: String, value: String, color: Color = CivicTheme.colors.text) {
    val colors = CivicTheme.colors
    Column(Modifier.weight(1f)) {
        Text(label, color = colors.secondaryText, fontSize = 17.sp, maxLines = 1)
        Text(value, color = if (value == UnitFormatter.NOT_AVAILABLE) colors.secondaryText else color, style = figureStyle(32.sp), maxLines = 1)
    }
}
