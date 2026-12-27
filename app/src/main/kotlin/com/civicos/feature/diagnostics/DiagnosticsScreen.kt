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
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.civicos.core.designsystem.figureStyle
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcModule
import com.civicos.core.model.DtcPriority
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.FreezeFrameField
import com.civicos.core.model.HondaReading
import com.civicos.core.model.ModuleReadStatus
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
    val technical = state.preferences.technicalMode
    // Borrar sólo con el auto detenido y el motor apagado (llave en ON).
    val clearBlockReason = when {
        !state.connection.isConnected -> "Conecta el escáner para borrar códigos."
        state.isStale -> "El auto dejó de responder; espera a que vuelva la conexión."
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
                    SectionTitle("Códigos de falla")
                    Spacer(Modifier.height(4.dp))
                    val (milText, milColor) = when (s.checkEngineOn) {
                        true -> "Check Engine encendido" to colors.danger
                        false -> "Check Engine apagado" to colors.success
                        null -> "Check Engine: N/D" to colors.secondaryText
                    }
                    Text(milText, style = MaterialTheme.typography.titleMedium, color = milColor)
                    result?.let {
                        Text(
                            "Última lectura: ${TimeFormat.time(it.timestampMs)}" + if (it.source.isSimulated) " (DATOS SIMULADOS)" else "",
                            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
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
                if (technical && r.unsupportedKinds.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No soportado por el vehículo: " + r.unsupportedKinds.joinToString { it.label.lowercase() },
                        style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(10.dp))
                ModuleHeader(DtcModule.ENGINE.label)
                if (r.engineCodes.isEmpty() && r.errorMessage == null) {
                    Text("Sin códigos de falla.", color = colors.success, style = MaterialTheme.typography.bodyLarge)
                }
                r.engineCodes.forEach { DtcItem(it) }
                AirbagSection(r)
            }
            Spacer(Modifier.height(8.dp))
            Text(DtcCatalog.DISCLAIMER, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
        }

        // Foto de la falla y borrado de códigos
        CivicCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle("Foto del momento de la falla")
                    Text(
                        "Cómo iba el auto cuando la computadora guardó el código.",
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
                        "Código que la provocó: ${frame.triggerCode ?: "N/D"}" + if (frame.source.isSimulated) " (DATOS SIMULADOS)" else "",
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
                        clearBlockReason ?: "Listo para borrar. Te pediremos confirmación. No toca los códigos de las bolsas de aire.",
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
            fun aged(label: String, reading: HondaReading) = s.agedReadings[reading]?.let { "$label, hace $it s" } ?: label
            val rows = listOf(
                "RPM" to UnitFormatter.rpm(s.rpm),
                "Velocidad" to "${UnitFormatter.speed(s.speedKmh, units.speed)} ${units.speed.symbol}",
                "Refrigerante" to UnitFormatter.temperature(s.coolantTempC, units.temperature),
                "Aire de admisión" to UnitFormatter.temperature(s.intakeAirTempC, units.temperature),
                "Acelerador" to UnitFormatter.percent(s.throttlePercent),
                "Carga del motor" to UnitFormatter.percent(s.engineLoadPercent),
                "Presión del múltiple" to UnitFormatter.decimal(s.manifoldPressureKpa, 0, " kPa"),
                "Nivel de gasolina" to UnitFormatter.percent(s.fuelLevelPercent),
                "Batería" to UnitFormatter.voltage(s.batteryVoltage),
                aged("Aceite de transmisión", HondaReading.TRANSMISSION_TEMP) to UnitFormatter.temperature(s.transmissionTempC, units.temperature),
                "Flujo de aire" to UnitFormatter.decimal(s.mafGramsPerSecond, 2, " g/s"),
                "Aceite del motor" to UnitFormatter.temperature(s.oilTempC, units.temperature),
                aged("Palanca", HondaReading.GEAR) to (s.gear?.label ?: UnitFormatter.NOT_AVAILABLE),
                "Freno" to when (s.brakePressed) { true -> "Pisado"; false -> "Suelto"; null -> UnitFormatter.NOT_AVAILABLE },
                aged("Aire acondicionado", HondaReading.AC) to when (s.acOn) { true -> "Encendido"; false -> "Apagado"; null -> UnitFormatter.NOT_AVAILABLE },
            ) + if (!technical) emptyList() else listOf(
                "Ajuste corto de mezcla" to UnitFormatter.decimal(s.shortTermFuelTrimPercent, 1, " %"),
                "Ajuste largo de mezcla" to UnitFormatter.decimal(s.longTermFuelTrimPercent, 1, " %"),
                aged("Presión de A/C (unidad sin confirmar)", HondaReading.AC_PRESSURE) to UnitFormatter.decimal(s.acPressureKpa, 0, " kPa"),
                "Voltaje del módulo" to UnitFormatter.voltage(s.controlModuleVoltage),
                "Voltaje del adaptador" to UnitFormatter.voltage(s.adapterVoltage),
            )
            rows.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    pair.forEach { (label, value) ->
                        Row(Modifier.weight(1f).padding(end = 36.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.weight(1f))
                            Text(value, style = MaterialTheme.typography.bodyMedium, color = if (value.startsWith("N/D")) colors.secondaryText else colors.text, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // Gráfica histórica
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Temperatura del refrigerante, últimos 2 min")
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
                    Text(h.code, style = MaterialTheme.typography.titleMedium, color = colors.text, modifier = Modifier.width(110.dp))
                    Text(
                        "${DtcKind.entries.firstOrNull { it.name == h.kind }?.label ?: h.kind}. Visto ${if (h.occurrences == 1) "1 vez" else "${h.occurrences} veces"}, la última el ${TimeFormat.dateTime(h.lastSeenMs)}",
                        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText, modifier = Modifier.weight(1f),
                    )
                    if (h.simulated) StatusPill("SIMULADO", colors.warning)
                }
                HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
            }
        }

        // Registro de anomalías
        if (technical) CivicCard(Modifier.fillMaxWidth()) {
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
private fun ModuleHeader(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = CivicTheme.colors.text,
        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
    )
}

/** Una lectura fallida o incompleta de las bolsas de aire nunca se presenta como «sin códigos». */
@Composable
private fun AirbagSection(result: DtcReadResult) {
    val colors = CivicTheme.colors
    Spacer(Modifier.height(8.dp))
    ModuleHeader(DtcModule.AIRBAG.label)
    val (text, color) = when (result.airbagStatus) {
        ModuleReadStatus.NOT_READ -> "No se revisó en esta lectura." to colors.secondaryText
        ModuleReadStatus.OK -> if (result.airbagCodes.isEmpty()) "Sin códigos de falla." to colors.success else null to colors.text
        ModuleReadStatus.INCOMPLETE -> "La respuesta llegó incompleta y puede haber más códigos. Vuelve a leer." to colors.warning
        ModuleReadStatus.NO_RESPONSE -> "El módulo no contestó, así que no se sabe si tiene códigos. Vuelve a leer." to colors.warning
    }
    if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
    result.airbagCodes.forEach { DtcItem(it) }
    if (result.airbagCodes.isNotEmpty()) {
        Text(
            "No desconectes ni pruebes nada de las bolsas de aire: llévalo a la agencia. Este código no se borra desde Civic OS.",
            style = MaterialTheme.typography.bodyLarge, color = colors.warning,
        )
    }
}

@Composable
private fun DtcItem(dtc: DiagnosticTroubleCode) {
    val colors = CivicTheme.colors
    val info = DtcCatalog.describe(dtc.displayCode)
    val priorityColor = when (info.priority) {
        DtcPriority.LOW -> colors.primary
        DtcPriority.MEDIUM -> colors.warning
        DtcPriority.HIGH, DtcPriority.CRITICAL -> colors.danger
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(dtc.displayCode, style = figureStyle(32.sp), color = colors.text)
            StatusPill("Prioridad ${info.priority.label.lowercase()}", priorityColor)
            StatusPill(
                when (dtc.activeNow) {
                    true -> "Falla presente ahora"
                    false -> "Guardado, no falla ahora"
                    null -> dtc.kind.label
                },
                if (dtc.activeNow == true) colors.danger else colors.secondaryText,
            )
        }
        if (info.hondaSpecific) {
            Text("Código propio de Honda", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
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
