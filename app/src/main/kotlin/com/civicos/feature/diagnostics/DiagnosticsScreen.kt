package com.civicos.feature.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.civicos.core.model.FreezeFrameField
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.core.common.TimeFormat
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.InfoBanner
import com.civicos.core.designsystem.LineChart
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.StatusPill
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcPriority
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.VehicleUiState
import com.civicos.vehicle.obd.DtcCatalog

@Composable
fun DiagnosticsScreen(state: VehicleUiState, viewModel: DiagnosticsViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val result by viewModel.lastResult.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val anomalies by viewModel.anomalies.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val coolantHistory by viewModel.coolantHistory.collectAsStateWithLifecycle()
    val freezeFrame by viewModel.freezeFrame.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val clearResult by viewModel.clearResult.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }
    val s = state.snapshot
    val units = state.preferences.units
    // Borrar sólo con el auto detenido y el motor apagado (llave en ON).
    val clearBlockReason = when {
        !state.connection.isConnected -> "Conecta el adaptador OBD2 para borrar códigos."
        state.isStale -> "Los datos están obsoletos; espera a que el adaptador responda."
        (s.speedKmh ?: 0.0) > 0.5 -> "Detén el auto para borrar códigos."
        s.engineRunning != false -> "Apaga el motor y deja la llave en ON (marcha) para borrar códigos."
        else -> null
    }

    if (showClearDialog) {
        ClearCodesDialog(
            simulated = s.source.isSimulated,
            onConfirm = {
                showClearDialog = false
                viewModel.clearCodesConfirmed()
            },
            onDismiss = { showClearDialog = false },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Estado general y lectura de códigos
        CivicCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Check Engine y códigos de falla")
                    Spacer(Modifier.height(6.dp))
                    val (milText, milColor) = when (s.checkEngineOn) {
                        true -> "MIL encendida · ${s.reportedDtcCount ?: "?"} código(s) confirmados" to colors.danger
                        false -> "MIL apagada" to colors.success
                        null -> "Estado de la MIL no disponible (N/D)" to colors.secondaryText
                    }
                    Text(milText, style = MaterialTheme.typography.titleMedium, color = milColor)
                    result?.let {
                        Text(
                            "Última lectura: ${TimeFormat.timeWithSeconds(it.timestampMs)}" + if (it.source.isSimulated) " · SIMULADO" else "",
                            style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                        )
                    }
                }
                if (reading) {
                    CircularProgressIndicator(Modifier.padding(end = 12.dp), color = colors.primary)
                }
                CivicButton("Leer códigos", onClick = viewModel::readCodes, icon = Icons.Outlined.Search, enabled = !reading)
            }
            result?.errorMessage?.let {
                Spacer(Modifier.height(8.dp))
                InfoBanner(it, colors.danger, Icons.Outlined.Info)
            }
            result?.let { r ->
                if (r.unsupportedKinds.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No soportado por el vehículo: " + r.unsupportedKinds.joinToString { it.label.lowercase() },
                        style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (r.codes.isEmpty() && r.errorMessage == null) {
                    Text("No se encontraron códigos almacenados, pendientes ni permanentes.", color = colors.success)
                }
                r.codes.forEach { DtcItem(it) }
            }
            Spacer(Modifier.height(8.dp))
            Text(DtcCatalog.DISCLAIMER, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        }

        // Foto de la falla y borrado de códigos
        CivicCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Foto del momento de la falla")
                    Text(
                        "Valores que guardó la computadora cuando registró el código (modo 02).",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
                    )
                }
                if (busy) CircularProgressIndicator(Modifier.padding(end = 12.dp), color = colors.primary)
                CivicButton("Ver foto", onClick = viewModel::readFreezeFrame, icon = Icons.Outlined.PhotoCamera, enabled = !busy, outlined = true)
            }
            freezeFrame?.let { ff ->
                Spacer(Modifier.height(8.dp))
                val frame = ff.frame
                if (frame == null) {
                    Text(ff.errorMessage ?: "Sin datos", style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
                } else {
                    Text(
                        "Código que la provocó: ${frame.triggerCode ?: "N/D"}" + if (frame.source.isSimulated) " · SIMULADO" else "",
                        style = MaterialTheme.typography.titleMedium, color = colors.text,
                    )
                    FreezeFrameField.entries.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            row.forEach { field ->
                                val v = frame.values[field]
                                val text = when {
                                    v == null -> UnitFormatter.NOT_AVAILABLE
                                    field.unit == "°C" -> UnitFormatter.temperature(v, units.temperature)
                                    field == FreezeFrameField.SPEED -> "${UnitFormatter.speed(v, units.speed)} ${units.speed.symbol}"
                                    else -> UnitFormatter.decimal(v, if (field == FreezeFrameField.RPM || field == FreezeFrameField.MAP) 0 else 1, " ${field.unit}")
                                }
                                Row(Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(field.label, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.weight(1f))
                                    Text(text, style = MaterialTheme.typography.bodyMedium, color = if (v == null) colors.secondaryText else colors.text, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = colors.outline.copy(alpha = 0.4f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Borrar códigos y apagar Check Engine")
                    Text(
                        clearBlockReason ?: "Listo para borrar. Te pediremos confirmación.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (clearBlockReason == null) colors.success else colors.secondaryText,
                    )
                }
                CivicButton(
                    "Borrar códigos", onClick = { showClearDialog = true }, icon = Icons.Outlined.DeleteForever,
                    enabled = clearBlockReason == null && !busy, color = colors.danger,
                )
            }
            clearResult?.let {
                Spacer(Modifier.height(6.dp))
                InfoBanner(
                    it.message + if (it.source.isSimulated) " (simulado)" else "",
                    if (it.success) colors.success else colors.danger, Icons.Outlined.Info,
                )
            }
        }

        // Datos en vivo
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Datos en vivo")
            Spacer(Modifier.height(6.dp))
            val rows = listOf(
                "RPM (010C)" to UnitFormatter.rpm(s.rpm),
                "Velocidad (010D)" to "${UnitFormatter.speed(s.speedKmh, units.speed)} ${units.speed.symbol}",
                "Refrigerante (0105)" to UnitFormatter.temperature(s.coolantTempC, units.temperature),
                "Aire de admisión (010F)" to UnitFormatter.temperature(s.intakeAirTempC, units.temperature),
                "Acelerador (0111)" to UnitFormatter.percent(s.throttlePercent),
                "Carga del motor (0104)" to UnitFormatter.percent(s.engineLoadPercent),
                "Presión del múltiple (010B)" to UnitFormatter.decimal(s.manifoldPressureKpa, 0, " kPa"),
                "Nivel de combustible (012F)" to UnitFormatter.percent(s.fuelLevelPercent),
                "Voltaje módulo (0142)" to UnitFormatter.voltage(s.controlModuleVoltage),
                "Voltaje adaptador (ATRV)" to UnitFormatter.voltage(s.adapterVoltage),
                "Flujo MAF (0110)" to UnitFormatter.decimal(s.mafGramsPerSecond, 2, " g/s"),
                "Aceite (015C)" to UnitFormatter.temperature(s.oilTempC, units.temperature),
                "Ajuste corto B1 (0106)" to UnitFormatter.decimal(s.shortTermFuelTrimPercent, 1, " %"),
                "Ajuste largo B1 (0107)" to UnitFormatter.decimal(s.longTermFuelTrimPercent, 1, " %"),
            )
            rows.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    pair.forEach { (label, value) ->
                        Row(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.weight(1f))
                            Text(value, style = MaterialTheme.typography.bodyMedium, color = if (value.startsWith("N/D")) colors.secondaryText else colors.text, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // Gráfica histórica
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Temperatura del refrigerante · últimos 2 min")
            Spacer(Modifier.height(8.dp))
            if (coolantHistory.size < 2) {
                Text("Recopilando datos…", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            } else {
                LineChart(
                    coolantHistory, Modifier.fillMaxWidth().height(120.dp),
                    minValue = 20f, maxValue = 130f,
                    thresholds = listOf(110f to colors.danger, 100f to colors.warning),
                )
            }
        }

        // Historial de DTC
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Historial de códigos") {
                if (history.any { it.simulated }) {
                    CivicButton("Borrar simulados", onClick = viewModel::clearSimulatedHistory, icon = Icons.Outlined.DeleteSweep, outlined = true)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (history.isEmpty()) {
                Text("Sin registros.", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            }
            history.take(30).forEach { h ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(h.code, style = MaterialTheme.typography.titleMedium, color = colors.text, modifier = Modifier.width(80.dp))
                    Text(
                        "${DtcKind.entries.firstOrNull { it.name == h.kind }?.label ?: h.kind} · visto ${h.occurrences} vez/veces · último ${TimeFormat.dateTime(h.lastSeenMs)}",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.weight(1f),
                    )
                    if (h.simulated) StatusPill("SIMULADO", colors.warning)
                }
                HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
            }
        }

        // Registro de anomalías
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Registro de anomalías")
            Spacer(Modifier.height(6.dp))
            if (anomalies.isEmpty()) {
                Text("Sin anomalías registradas.", color = colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            }
            anomalies.take(20).forEach { a ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(TimeFormat.dateTime(a.timestampMs), style = MaterialTheme.typography.labelMedium, color = colors.secondaryText, modifier = Modifier.width(150.dp))
                    Text(a.message, style = MaterialTheme.typography.bodyMedium, color = colors.text, modifier = Modifier.weight(1f))
                    if (a.simulated) StatusPill("SIMULADO", colors.warning)
                }
            }
        }
    }
}

@Composable
private fun DtcItem(dtc: DiagnosticTroubleCode) {
    val colors = CivicTheme.colors
    val info = DtcCatalog.describe(dtc.code)
    val priorityColor = when (info.priority) {
        DtcPriority.LOW -> colors.primary
        DtcPriority.MEDIUM -> colors.warning
        DtcPriority.HIGH, DtcPriority.CRITICAL -> colors.danger
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(dtc.code, style = MaterialTheme.typography.titleLarge, color = colors.text)
            StatusPill(dtc.kind.label.uppercase(), colors.secondaryText)
            StatusPill("PRIORIDAD ${info.priority.label.uppercase()}", priorityColor)
            Text(dtc.system.label, style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
        }
        if (info.hondaSpecific) {
            StatusPill("CÓDIGO PROPIO DE HONDA", colors.accent, Modifier.padding(vertical = 4.dp))
        }
        Text(info.description, style = MaterialTheme.typography.bodyLarge, color = colors.text)
        if (info.explanation.isNotBlank()) {
            Text("Qué significa: ${info.explanation}", style = MaterialTheme.typography.bodyLarge, color = colors.text)
        }
        if (info.possibleCauses.isNotEmpty()) {
            Text("Posibles causas: " + info.possibleCauses.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        }
        Text("Recomendación: ${info.recommendation}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        HorizontalDivider(Modifier.padding(top = 6.dp), color = colors.outline.copy(alpha = 0.4f))
    }
}

@Composable
private fun ClearCodesDialog(simulated: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = CivicTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardElevated,
        icon = { Icon(Icons.Outlined.WarningAmber, null, tint = colors.warning) },
        title = { Text("¿Borrar los códigos de falla?" + if (simulated) " (simulador)" else "", color = colors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Borrar sólo apaga la luz: no repara nada. Si la falla sigue, el código y la luz regresan.",
                    "También se borra la foto de la falla, así que un mecánico ya no podrá verla.",
                    "Se reinician los monitores de emisiones: el auto no pasará la verificación hasta manejar varios días.",
                    "Hazlo con el auto estacionado, el motor apagado y la llave en ON.",
                    "Los códigos permanentes no se borran con esto: se quitan solos cuando el auto confirma la reparación.",
                ).forEach { Text("• $it", color = colors.text, style = MaterialTheme.typography.bodyLarge) }
            }
        },
        confirmButton = { CivicButton("Sí, borrar", onClick = onConfirm, color = colors.danger) },
        dismissButton = { CivicButton("Cancelar", onClick = onDismiss, outlined = true, color = colors.secondaryText) },
    )
}
