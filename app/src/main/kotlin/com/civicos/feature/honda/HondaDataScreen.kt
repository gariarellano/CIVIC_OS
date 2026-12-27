package com.civicos.feature.honda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import com.civicos.core.designsystem.CardShape
import com.civicos.core.designsystem.StatusPill
import com.civicos.vehicle.obd.EcuRoute
import com.civicos.vehicle.obd.Evidence
import com.civicos.vehicle.obd.HondaDid
import com.civicos.vehicle.obd.HondaSignalCatalog
import com.civicos.vehicle.obd.SaePidNames
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Insights
import com.civicos.core.designsystem.StatusDot
import com.civicos.vehicle.obd.BitSignal
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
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
import com.civicos.core.designsystem.MetricTile
import com.civicos.core.designsystem.OptionSelector
import com.civicos.core.designsystem.SectionTitle
import com.civicos.core.designsystem.SwitchRow
import com.civicos.core.model.UnitFormatter
import com.civicos.feature.shell.VehicleUiState
import com.civicos.vehicle.obd.EcuTarget
import com.civicos.vehicle.obd.EnhancedReadResult
import com.civicos.vehicle.obd.LeverPosition
import com.civicos.vehicle.obd.LeverProbeAnalyzer
import androidx.compose.runtime.LaunchedEffect

@Composable
fun HondaDataScreen(state: VehicleUiState, viewModel: HondaDataViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val realConnected = state.snapshot.source.isReal && state.connection.isConnected
    val canInteract = realConnected && !state.isMovingWithRealData

    // Por seguridad, todo lo manual se detiene si el auto se mueve.
    LaunchedEffect(state.isMovingWithRealData) {
        if (state.isMovingWithRealData) {
            if (ui.leverWatching) viewModel.setLeverWatching(false)
            if (ui.labRunningAll) viewModel.stopLab()
            if (ui.benchmarkProgress != null) viewModel.stopBenchmark()
            if (ui.scannerProgress != null) viewModel.stopMeasuring()
        }
    }
    LaunchedEffect(realConnected) { viewModel.refreshAdapterInfo() }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LabSidebar(ui, viewModel, realConnected, canInteract, state.isMovingWithRealData, Modifier.width(318.dp).fillMaxHeight())
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (ui.section) {
                LabSection.SIGNALS -> SignalsSection(ui, canInteract, viewModel)
                LabSection.PIDS -> PidsSection(ui, realConnected)
                LabSection.ADAPTER -> AdapterSection(ui, canInteract, viewModel)
                LabSection.TOOLS -> {
                    CivicCard(Modifier.fillMaxWidth()) {
                        SectionTitle("Computadora a consultar")
                        Spacer(Modifier.height(8.dp))
                        OptionSelector(
                            options = EcuTarget.entries, selected = ui.target, label = { it.label },
                            onSelect = viewModel::setTarget, enabled = canInteract && !ui.scanning,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    LeverProbeCard(ui, canInteract, viewModel)
                    ScannerCard(ui, canInteract, viewModel)
                }
            }
            Text(HondaSignalCatalog.ATTRIBUTION, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
        }
    }
}

/**
 * Panel izquierdo: identidad del laboratorio, estado del escáner, resumen,
 * secciones y acciones. Fijo, para que lo importante siempre esté a la vista.
 */
@Composable
private fun LabSidebar(
    ui: HondaDataUiState,
    viewModel: HondaDataViewModel,
    realConnected: Boolean,
    canInteract: Boolean,
    moving: Boolean,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val responded = ui.labResults.values.count { it.result is EnhancedReadResult.Value || it.result is EnhancedReadResult.Incomplete }
    val tested = ui.labResults.size
    var decodedSignals = 0
    for ((did, p) in ui.labResults) {
        decodedSignals += viewModel.catalog.firstOrNull { it.did == did }?.arrived(p.result) ?: 0
    }
    val pcmRoute = ui.labResults.values.mapNotNull { it.route }.firstOrNull { it == EcuRoute.PCM_11 || it == EcuRoute.PCM_29 }

    Column(
        modifier.clip(CardShape)
            .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.20f), colors.card, colors.card)))
            .border(1.dp, colors.primary.copy(alpha = 0.40f), CardShape)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(colors.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Science, null, tint = colors.primary, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Laboratorio Honda", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    "Civic 2013 · R18Z1" + (pcmRoute?.let { " · ruta ${it.shortLabel}" } ?: ""),
                    color = if (pcmRoute != null) colors.accent else colors.secondaryText, fontSize = 15.sp, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val (statusText, statusColor) = when {
            !realConnected -> "Sin escáner: conecta el OBD2" to colors.warning
            moving -> "En movimiento: consultas en pausa" to colors.warning
            else -> "Escáner listo · sólo lectura" to colors.success
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(statusColor.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(statusColor, size = 10.dp)
            Spacer(Modifier.width(8.dp))
            Text(statusText, color = statusColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryTile("Probadas", "$tested/${viewModel.catalog.size}", colors.text, Modifier.weight(1f))
            SummaryTile("Responden", "$responded", if (responded > 0) colors.success else colors.secondaryText, Modifier.weight(1f))
            SummaryTile("Señales", "$decodedSignals", if (decodedSignals > 0) colors.success else colors.secondaryText, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        LabSection.entries.forEach { section ->
            val selected = section == ui.section
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (selected) colors.primary else Color.Transparent)
                    .clickable { viewModel.setSection(section) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (section) {
                        LabSection.SIGNALS -> Icons.Outlined.Insights
                        LabSection.PIDS -> Icons.Outlined.GridView
                        LabSection.ADAPTER -> Icons.Outlined.Speed
                        LabSection.TOOLS -> Icons.Outlined.Build
                    },
                    null, tint = if (selected) Color.White else colors.secondaryText, modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    section.label, color = if (selected) Color.White else colors.text, fontSize = 18.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f),
                )
                val badge = when (section) {
                    LabSection.SIGNALS -> if (tested > 0) "$responded/$tested" else null
                    LabSection.PIDS -> ui.adapter?.supportedPids?.count { it % 0x20 != 0 }?.takeIf { it > 0 }?.toString()
                    LabSection.ADAPTER -> ui.benchmark?.let { "%.0f/s".format(it.validPerSecond) }
                    LabSection.TOOLS -> null
                }
                if (badge != null) Text(badge, color = if (selected) Color.White else colors.secondaryText, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (ui.labRunningAll) {
            LinearProgressIndicator(
                progress = { tested / viewModel.catalog.size.toFloat() }, color = colors.primary, trackColor = colors.outline,
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.labRunningAll) {
                LabAction("Detener", Icons.Outlined.Stop, filled = false, enabled = true, onClick = viewModel::stopLab, modifier = Modifier.weight(1f))
            } else {
                LabAction("Probar todo", Icons.Outlined.PlayArrow, filled = true, enabled = canInteract, onClick = viewModel::probeAll, modifier = Modifier.weight(1f))
            }
            LabAction(
                if (copied) "Copiado" else "Reporte", Icons.Outlined.ContentCopy, filled = false, enabled = true,
                onClick = { clipboard.setText(AnnotatedString(viewModel.buildReport())); copied = true },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Botón compacto del panel: cabe en media columna sin partir el texto. */
@Composable
private fun LabAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val tint = when {
        !enabled -> colors.secondaryText
        filled -> Color.White
        else -> colors.text
    }
    Row(
        modifier.height(48.dp).clip(shape)
            .background(if (filled && enabled) colors.primary else Color.Transparent)
            .border(1.dp, if (filled && enabled) colors.primary else colors.outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = tint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SummaryTile(label: String, value: String, valueColor: Color, modifier: Modifier) {
    val colors = CivicTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(colors.background.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label, color = colors.secondaryText, fontSize = 13.sp, maxLines = 1)
        Text(value, color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalsSection(ui: HondaDataUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    CivicCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Text("Cómo leer esta sección", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Tu Civic habla CAN de 29 bits, así que las consultas van por DA0E (motor) y DA1D (transmisión). " +
                "Los números salen en ámbar porque ninguno está confirmado: sólo se dan por buenos cuando coinciden con el tablero.",
            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Evidence.entries.forEach { EvidenceChip(it) }
        }
    }
    viewModel.catalog.forEach { did ->
        DidCard(did, ui.labResults[did.did], ui.labBusyDid == did.did, canInteract && ui.labBusyDid == null, viewModel)
    }
}

@Composable
private fun evidenceColor(evidence: Evidence): Color {
    val colors = CivicTheme.colors
    return when (evidence) {
        Evidence.OBSERVED -> colors.success
        Evidence.MODEL_YEAR_SUPPORTED -> colors.accent
        Evidence.UNDECODED -> colors.secondaryText
        Evidence.EXPERIMENTAL -> colors.warning
    }
}

@Composable
private fun EvidenceChip(evidence: Evidence) {
    StatusPill(evidence.label.uppercase(), evidenceColor(evidence))
}

/** Tarjeta de una consulta Honda: encabezado, señales en mosaicos, estado y datos crudos. */
@Composable
private fun DidCard(
    did: HondaDid,
    probe: DidProbe?,
    busy: Boolean,
    canInteract: Boolean,
    viewModel: HondaDataViewModel,
) {
    val colors = CivicTheme.colors
    val value = probe?.result as? EnhancedReadResult.Value
    val partial = probe?.result as? EnhancedReadResult.Incomplete
    // Con partes perdidas también sirve si llegó todo lo que se lee de este bloque.
    val gotAll = value != null || partial != null && did.signals.isNotEmpty() && did.arrived(partial) == did.signals.size
    val stripe = when {
        gotAll -> colors.success
        partial != null -> colors.warning
        else -> evidenceColor(did.evidence)
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(CardShape).background(colors.card)
            .border(1.dp, if (gotAll) colors.success.copy(alpha = 0.5f) else colors.outline.copy(alpha = 0.6f), CardShape),
    ) {
        // Franja de color: de un vistazo, qué tan confirmada está la consulta.
        Box(Modifier.width(6.dp).fillMaxHeight().background(stripe))
        Column(Modifier.weight(1f).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "22 ${did.hexId}", color = colors.text, fontSize = 17.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.cardElevated).padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(did.title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    EvidenceChip(if (value != null && did.evidence != Evidence.EXPERIMENTAL) Evidence.OBSERVED else did.evidence)
                }
                Spacer(Modifier.width(10.dp))
                CivicButton(
                    when {
                        busy -> "…"
                        probe == null -> "Consultar"
                        else -> "Repetir"
                    },
                    onClick = { viewModel.probeDid(did) }, icon = Icons.Outlined.Sync, enabled = canInteract, outlined = probe != null,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(did.description, color = colors.secondaryText, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (value != null && did.bytesNeeded > value.data.size) {
                Spacer(Modifier.height(8.dp))
                InfoBanner(
                    "Llegaron ${value.data.size} bytes y la definición necesita ${did.bytesNeeded}. " +
                        "Los escaneos reales del Civic 2013 traen 54: la respuesta se cortó en el escáner. Copia el reporte y mándamelo.",
                    colors.warning, Icons.Outlined.WarningAmber,
                )
            }
            if (did.signals.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                did.signals.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { sig -> SignalTile(sig, sig.valueIn(probe?.result), Modifier.weight(1f)) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        busy -> "Consultando…"
                        probe == null -> "Rutas: " + did.routes.joinToString(" → ") { it.shortLabel }
                        partial != null -> did.describePartial(partial)
                        probe.route != null -> "✓ Respondió por ${probe.route.shortLabel} · ${TimeFormat.timeWithSeconds(probe.atMs)}"
                        else -> probe.attempts.joinToString(" · ") { (r, res) -> r.shortLabel + ": " + shortDescribe(res) }
                    },
                    color = when {
                        probe?.route != null || gotAll -> colors.success
                        partial != null -> colors.warning
                        else -> colors.secondaryText
                    },
                    fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
            }
            val hex = when (val r = probe?.result) {
                is EnhancedReadResult.Value -> r.hex
                is EnhancedReadResult.Incomplete -> r.hex
                else -> null
            }
            if (!hex.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    hex, color = colors.secondaryText, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.background).padding(8.dp),
                )
            }
        }
    }
}

/** Mosaico de una señal: nombre arriba, valor grande abajo (N/D si no hay dato). */
@Composable
private fun SignalTile(sig: BitSignal, decoded: Double?, modifier: Modifier) {
    val colors = CivicTheme.colors
    val doubtful = decoded != null && !sig.isPlausible(decoded)
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(colors.cardElevated).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(sig.label, color = colors.secondaryText, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                decoded?.let { formatSignal(it, sig.decimals) } ?: UnitFormatter.NOT_AVAILABLE,
                // Nada está confirmado con el tablero todavía: se muestra en ámbar.
                color = if (decoded == null) colors.secondaryText else colors.warning,
                fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            if (decoded != null && sig.unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(sig.unit, color = colors.secondaryText, fontSize = 14.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            if (doubtful) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Outlined.WarningAmber, "Valor fuera de rango", tint = colors.warning, modifier = Modifier.size(18.dp))
            }
        }
        if (decoded != null) {
            Text(if (doubtful) "fuera de rango" else "sin confirmar", color = colors.warning, fontSize = 12.sp, maxLines = 1)
        }
    }
}

private fun formatSignal(value: Double, decimals: Int): String =
    if (decimals == 0) "%,d".format(value.toLong()) else "%.${decimals}f".format(value)

private fun shortDescribe(result: EnhancedReadResult): String = when (result) {
    is EnhancedReadResult.Value -> "responde"
    is EnhancedReadResult.Incomplete -> "llegó una parte"
    is EnhancedReadResult.Negative -> if (result.code == 0x31 || result.code == 0x11) "no existe" else "rechazada"
    EnhancedReadResult.NoResponse -> "sin respuesta"
    is EnhancedReadResult.Failure -> result.message
}

/** Inventario: qué PIDs estándar anuncia tu Civic. */
@Composable
private fun PidsSection(ui: HondaDataUiState, realConnected: Boolean) {
    val colors = CivicTheme.colors
    val pids = ui.adapter?.supportedPids.orEmpty().filter { it % 0x20 != 0 }
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("PIDs estándar que anuncia tu Civic") {
            Text("${pids.size}", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Lista que da la computadora del motor al preguntar 0100, 0120… hasta 01C0. Civic OS sólo pide los que aparecen aquí.",
            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        if (pids.isEmpty()) {
            Text(
                if (realConnected) "Aún no hay lista. Reconecta el escáner para leerla." else "Conecta el escáner para ver la lista.",
                style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText,
            )
        } else {
            pids.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { pid ->
                        Row(
                            Modifier.weight(1f).padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(colors.cardElevated)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("01 ${SaePidNames.hex(pid)}", color = colors.primary, fontSize = 16.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(10.dp))
                            Text(SaePidNames.name(pid), color = colors.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Datos del adaptador y prueba de velocidad. */
@Composable
private fun AdapterSection(ui: HondaDataUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Tu escáner")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                MetricTile("Versión que reporta", ui.adapter?.version ?: UnitFormatter.NOT_AVAILABLE, Modifier.weight(1f), icon = Icons.Outlined.Memory)
                MetricTile("Protocolo con el auto", ui.adapter?.protocol ?: UnitFormatter.NOT_AVAILABLE, Modifier.weight(1.4f), icon = Icons.Outlined.Cable)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "La versión es lo que dice el chip; los clones baratos a veces dicen v1.5 aunque sean otra cosa. Lo que importa es la prueba de velocidad.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
        }
        MeasureScannerCard(ui, canInteract, viewModel)
        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Prueba de velocidad") {
                val running = ui.benchmarkProgress != null
                if (running) CivicButton("Detener", onClick = viewModel::stopBenchmark, icon = Icons.Outlined.Stop, outlined = true)
                else CivicButton("Medir 20 s", onClick = viewModel::runBenchmark, icon = Icons.Outlined.Speed, enabled = canInteract && ui.scannerProgress == null)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Pide RPM y velocidad sin parar durante 20 segundos para saber cuántas lecturas por segundo aguanta tu escáner. Hazlo estacionado.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
            ui.benchmarkProgress?.let {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { it }, color = colors.primary, trackColor = colors.outline, modifier = Modifier.fillMaxWidth().height(8.dp))
            }
            ui.benchmarkMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.warning) }
            val b = ui.benchmark
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                MetricTile(
                    "Lecturas por segundo", b?.let { "%.1f".format(it.validPerSecond) } ?: UnitFormatter.NOT_AVAILABLE,
                    Modifier.weight(1.2f), valueColor = if (b == null) colors.secondaryText else colors.primary,
                )
                MetricTile("Respuesta típica", b?.latencyP50Ms?.toString() ?: UnitFormatter.NOT_AVAILABLE, Modifier.weight(1f), unit = "ms")
                MetricTile("Respuesta lenta", b?.latencyP95Ms?.toString() ?: UnitFormatter.NOT_AVAILABLE, Modifier.weight(1f), unit = "ms")
                MetricTile(
                    "Fallas", b?.let { "%.0f".format(it.errorRatePercent) } ?: UnitFormatter.NOT_AVAILABLE, Modifier.weight(0.8f), unit = "%",
                    valueColor = if (b != null && b.errorRatePercent > 5) colors.warning else colors.text,
                )
            }
            if (b != null) {
                Spacer(Modifier.height(8.dp))
                val rate = b.validPerSecond
                Text(
                    when {
                        rate >= 15 -> "Excelente: alcanza para RPM y velocidad 5 veces por segundo y todo lo demás."
                        rate >= 6 -> "Suficiente: el tablero funciona bien; los datos lentos se piden menos seguido."
                        rate > 0 -> "Lento: el tablero se actualiza, pero conviene un escáner mejor si quieres agujas fluidas."
                        else -> "No hubo respuestas válidas. Revisa que el motor esté encendido."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (rate >= 6) colors.success else colors.warning,
                )
                Text(
                    "${b.requests} pedidas · ${b.valid} válidas · ${b.noData} sin datos · ${b.errors} errores · ${b.timeouts} tiempo agotado",
                    style = MaterialTheme.typography.labelSmall, color = colors.secondaryText,
                )
            }
        }
    }
}

/** Mide en el auto qué formas de leer aguanta el escáner, para decidir con datos y no a ojo. */
@Composable
private fun MeasureScannerCard(ui: HondaDataUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("Medir mi escáner") {
            if (ui.scannerProgress != null) CivicButton("Detener", onClick = viewModel::stopMeasuring, icon = Icons.Outlined.Stop, outlined = true)
            else CivicButton("Medir 1 min", onClick = viewModel::measureScanner, icon = Icons.Outlined.Speed, enabled = canInteract && ui.benchmarkProgress == null)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Compara varias formas de leer para saber cuál es la más rápida y con cuál llegan más partes de los datos Honda. " +
                "Hazlo estacionado y con el motor encendido; mientras mide, el tablero se queda en pausa.",
            style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
        )
        ui.scannerProgress?.let {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { it }, color = colors.primary, trackColor = colors.outline, modifier = Modifier.fillMaxWidth().height(8.dp))
        }
        ui.scannerMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.warning) }
        val report = ui.scannerReport ?: return@CivicCard
        Spacer(Modifier.height(10.dp))
        MeasureRow("RPM y velocidad", "Datos por segundo", "Bien leídos", null, header = true)
        report.standard.forEach { MeasureRow(it.mode.label.replaceFirstChar(Char::uppercase), "%.1f".format(it.valuesPerSecond), "${it.valid} de ${it.asked}", null) }
        report.blocks.groupBy { it.did }.forEach { (did, rows) ->
            Spacer(Modifier.height(10.dp))
            MeasureRow(if (did == 0x2221) "Palanca (22 2221)" else "Aire (22 2610)", "Tarda", "Partes que llegan", "Llegó el dato", header = true)
            rows.forEach { b ->
                if (b.accepted) MeasureRow(b.mode.label, b.averageMs?.let { "%.0f ms".format(it) } ?: "N/D", "%.1f de 9".format(b.frames ?: 0.0), "${b.useful} de ${b.reads}")
                else MeasureRow(b.mode.label, "No lo acepta", "", "")
            }
        }
    }
}

@Composable
private fun MeasureRow(name: String, first: String, second: String, third: String?, header: Boolean = false) {
    val colors = CivicTheme.colors
    val color = if (header) colors.secondaryText else colors.text
    val size = if (header) 15.sp else 17.sp
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(name, color = color, fontSize = size, fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, modifier = Modifier.weight(1.4f))
        listOf(first, second, third.orEmpty()).forEach { Text(it, color = color, fontSize = size, maxLines = 1, modifier = Modifier.weight(1f)) }
    }
}

@Composable
private fun ScannerCard(ui: HondaDataUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    val prefix = ui.scanPrefix.toString(16).uppercase().padStart(2, '0')
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("Escáner de identificadores (servicio 22)")
        Spacer(Modifier.height(6.dp))
        Text(
            "Pregunta uno por uno los 256 identificadores $prefix 00 a $prefix FF y muestra cuáles responde tu auto. Tarda alrededor de un minuto. Hazlo con el auto estacionado.",
            style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CivicButton("−", onClick = { viewModel.changePrefix(-1) }, enabled = !ui.scanning, outlined = true)
            Text("$prefix xx", color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            CivicButton("+", onClick = { viewModel.changePrefix(1) }, enabled = !ui.scanning, outlined = true)
            Spacer(Modifier.weight(1f))
            if (ui.scanning) {
                CivicButton("Detener", onClick = viewModel::cancelScan, icon = Icons.Outlined.Stop, outlined = true)
            } else {
                CivicButton("Escanear", onClick = viewModel::startScan, icon = Icons.Outlined.Search, enabled = canInteract)
            }
        }
        if (ui.scanning || ui.scanProgress > 0) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { ui.scanProgress / 256f }, color = colors.primary, trackColor = colors.outline,
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${ui.scanProgress}/256 · Responden: ${ui.scanHits.size} · No soportados: ${ui.scanRejected} · Sin respuesta: ${ui.scanSilent}",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
        }
        ui.scanMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.warning) }
        ui.scanHits.forEach { hit ->
            val did = hit.did.toString(16).uppercase().padStart(4, '0')
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("22 $did", color = colors.text, fontSize = 19.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(150.dp))
                Text(describe(hit.result), color = colors.secondaryText, fontSize = 18.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun LeverProbeCard(ui: HondaDataUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle("Prueba de la palanca (buscar la marcha)")
        Spacer(Modifier.height(6.dp))
        Text(
            "Con el auto detenido, motor encendido, freno de mano puesto y el pie en el freno: activa la lectura, " +
                "pon la palanca en cada posición, espera 2 segundos y toca su botón. Así vemos qué byte cambia con la palanca.",
            style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText,
        )
        SwitchRow(
            "Leer cada segundo", ui.leverWatching, viewModel::setLeverWatching,
            subtitle = "Identificadores: " + ui.leverDids.joinToString(", ") { "22 " + it.toString(16).uppercase().padStart(4, '0') },
            enabled = canInteract || ui.leverWatching,
        )
        ui.leverDids.forEach { did ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("22 " + did.toString(16).uppercase().padStart(4, '0'), color = colors.text, fontSize = 19.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(150.dp))
                Text(describe(ui.leverLatest[did]), color = colors.text, fontSize = 19.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            LeverPosition.entries.forEach { pos ->
                CivicButton(
                    pos.label + if (pos in ui.leverSamples) " ✓" else "",
                    onClick = { viewModel.captureLever(pos) },
                    enabled = canInteract && ui.leverWatching,
                    outlined = pos !in ui.leverSamples,
                )
            }
            Spacer(Modifier.weight(1f))
            CivicButton("Borrar", onClick = viewModel::clearLever, enabled = ui.leverSamples.isNotEmpty(), outlined = true)
        }
        if (ui.leverSamples.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            ui.leverSamples.entries.sortedBy { it.key.ordinal }.forEach { (pos, values) ->
                Text(
                    pos.label + ":  " + values.entries.sortedBy { it.key }.joinToString("   ") { (did, data) ->
                        did.toString(16).uppercase() + " = " + data.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') }
                    },
                    color = colors.text, fontSize = 18.sp, fontFamily = FontFamily.Monospace,
                )
            }
            val changes = LeverProbeAnalyzer.changes(ui.leverSamples)
            Spacer(Modifier.height(6.dp))
            when {
                ui.leverSamples.size < 2 -> Text("Captura al menos dos posiciones para comparar.", style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText)
                changes.isEmpty() -> Text("Ningún byte cambió con la palanca: estos identificadores no parecen ser la marcha.", style = MaterialTheme.typography.bodyLarge, color = colors.warning)
                else -> changes.forEach { c ->
                    Text(
                        "22 ${c.did.toString(16).uppercase()} byte ${c.index + 1}: " +
                            c.values.entries.joinToString("  ") { (p, v) -> p.label + "=" + v.toString(16).uppercase().padStart(2, '0') } +
                            if (c.distinguishesAll) "  → distinto en cada posición, posible marcha" else "  → cambia, pero repite valores",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (c.distinguishesAll) colors.success else colors.text,
                    )
                }
            }
            Text(
                "Toma una foto de esta tarjeta y mándamela: con eso confirmo la marcha antes de mostrarla en el tablero.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
        }
    }
}

private fun describe(result: EnhancedReadResult?): String = when (result) {
    null -> "Sin consultar"
    is EnhancedReadResult.Value -> "Responde: ${result.hex}"
    is EnhancedReadResult.Incomplete ->
        "Llegó una parte: ${result.received} de ${result.expected} bytes (${result.hex})"
    is EnhancedReadResult.Negative -> result.description
    EnhancedReadResult.NoResponse -> "Sin respuesta (N/D)"
    is EnhancedReadResult.Failure -> result.message
}
