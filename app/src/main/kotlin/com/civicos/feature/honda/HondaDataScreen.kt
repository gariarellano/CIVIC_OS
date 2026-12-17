package com.civicos.feature.honda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
        }
    }
    LaunchedEffect(realConnected) { viewModel.refreshAdapterInfo() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabHeader(ui, viewModel, realConnected, canInteract)
        if (!realConnected) {
            InfoBanner(
                "Conecta el escáner OBD2 para consultar. Con el simulador no se muestran datos Honda: nada aquí es inventado.",
                colors.warning, Icons.Outlined.WarningAmber,
            )
        } else if (state.isMovingWithRealData) {
            InfoBanner("Por seguridad, las consultas manuales se desactivan con el auto en movimiento.", colors.warning, Icons.Outlined.WarningAmber)
        }
        OptionSelector(
            options = LabSection.entries, selected = ui.section, label = { it.label },
            onSelect = viewModel::setSection, modifier = Modifier.fillMaxWidth(),
        )
        when (ui.section) {
            LabSection.SIGNALS -> SignalsSection(ui, state, canInteract, viewModel)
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

/** Encabezado: título, estado, resumen y acciones principales. */
@Composable
private fun LabHeader(ui: HondaDataUiState, viewModel: HondaDataViewModel, realConnected: Boolean, canInteract: Boolean) {
    val colors = CivicTheme.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val responded = ui.labResults.values.count { it.result is EnhancedReadResult.Value }
    val tested = ui.labResults.size
    var decodedSignals = 0
    for ((did, p) in ui.labResults) {
        val data = (p.result as? EnhancedReadResult.Value)?.data ?: continue
        decodedSignals += viewModel.catalog.firstOrNull { it.did == did }?.signals?.count { it.decode(data) != null } ?: 0
    }
    val pcmRoute = ui.labResults.values.mapNotNull { it.route }.firstOrNull { it == EcuRoute.PCM_11 || it == EcuRoute.PCM_29 }
    Box(
        Modifier.fillMaxWidth().clip(CardShape)
            .background(Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.22f), colors.card, colors.card)))
            .border(1.dp, colors.primary.copy(alpha = 0.45f), CardShape)
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Science, null, tint = colors.primary, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Laboratorio Honda", color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Civic 2013 · 1.8 R18Z1 · automático de 5 · sólo lectura",
                        color = colors.secondaryText, fontSize = 17.sp,
                    )
                }
                StatusPill(
                    if (realConnected) "ESCÁNER CONECTADO" else "SIN ESCÁNER",
                    if (realConnected) colors.success else colors.secondaryText,
                )
                Spacer(Modifier.width(12.dp))
                CivicButton(
                    if (copied) "Copiado" else "Copiar reporte",
                    onClick = { clipboard.setText(AnnotatedString(viewModel.buildReport())); copied = true },
                    icon = Icons.Outlined.ContentCopy, outlined = true,
                )
                Spacer(Modifier.width(10.dp))
                if (ui.labRunningAll) {
                    CivicButton("Detener", onClick = viewModel::stopLab, icon = Icons.Outlined.Stop, outlined = true)
                } else {
                    CivicButton("Probar todo", onClick = viewModel::probeAll, icon = Icons.Outlined.PlayArrow, enabled = canInteract)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryTile("Consultas probadas", "$tested / ${viewModel.catalog.size}", colors.text, Modifier.weight(1f))
                SummaryTile("Responden en tu Civic", "$responded", if (responded > 0) colors.success else colors.secondaryText, Modifier.weight(1f))
                SummaryTile("Señales con valor", "$decodedSignals", if (decodedSignals > 0) colors.success else colors.secondaryText, Modifier.weight(1f))
                SummaryTile("Ruta del motor", pcmRoute?.shortLabel ?: "Sin probar", if (pcmRoute != null) colors.accent else colors.secondaryText, Modifier.weight(1f))
            }
            if (ui.labRunningAll) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { tested / viewModel.catalog.size.toFloat() }, color = colors.primary, trackColor = colors.outline,
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, valueColor: Color, modifier: Modifier) {
    val colors = CivicTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(colors.background.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, color = colors.secondaryText, fontSize = 15.sp, maxLines = 1)
        Text(value, color = valueColor, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SignalsSection(ui: HondaDataUiState, state: VehicleUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Evidence.entries.forEach { EvidenceChip(it) }
    }
    Text(
        "Cada consulta se prueba primero por 7E0 (11 bits, la que ya contestó tu Civic) y luego por DA0E (29 bits, la que documenta la comunidad). " +
            "Un valor sólo se da por bueno cuando coincide con el tablero.",
        style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
    )
    viewModel.catalog.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { did ->
                DidCard(did, ui.labResults[did.did], ui.labBusyDid == did.did, state, canInteract && ui.labBusyDid == null, viewModel, Modifier.weight(1f))
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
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

@Composable
private fun DidCard(
    did: HondaDid,
    probe: DidProbe?,
    busy: Boolean,
    state: VehicleUiState,
    canInteract: Boolean,
    viewModel: HondaDataViewModel,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    val value = probe?.result as? EnhancedReadResult.Value
    val accent = when {
        value != null -> colors.success
        probe?.result is EnhancedReadResult.Incomplete -> colors.warning
        else -> null
    }
    CivicCard(modifier, accent = accent, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "22 ${did.hexId}", color = colors.text, fontSize = 17.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.cardElevated).padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(did.title, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            EvidenceChip(if (value != null && did.evidence != Evidence.EXPERIMENTAL) Evidence.OBSERVED else did.evidence)
        }
        Spacer(Modifier.height(6.dp))
        Text(did.description, color = colors.secondaryText, fontSize = 15.sp, maxLines = 3)
        if (did.signals.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            did.signals.forEach { sig ->
                val decoded = value?.data?.let { sig.decode(it) }
                val text = decoded?.let { formatSignal(it, sig.decimals) } ?: UnitFormatter.NOT_AVAILABLE
                val doubtful = decoded != null && !sig.isPlausible(decoded)
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sig.label, color = colors.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(
                        text, color = when {
                            decoded == null -> colors.secondaryText
                            doubtful -> colors.warning
                            else -> colors.text
                        },
                        fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    if (decoded != null && sig.unit.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Text(sig.unit, color = colors.secondaryText, fontSize = 15.sp)
                    }
                    if (doubtful) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.WarningAmber, "Valor fuera de rango", tint = colors.warning, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val hex = when (val r = probe?.result) {
            is EnhancedReadResult.Value -> r.hex
            is EnhancedReadResult.Incomplete -> r.hex
            else -> null
        }
        if (hex != null) {
            Text(
                hex, color = colors.secondaryText, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.background).padding(8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        busy -> "Consultando…"
                        probe == null -> "Rutas: " + did.routes.joinToString(" → ") { it.shortLabel }
                        probe.route != null -> "Respondió por ${probe.route.shortLabel}"
                        else -> probe.attempts.joinToString(" · ") { (r, res) -> r.shortLabel + ": " + shortDescribe(res) }
                    },
                    color = when {
                        probe?.route != null -> colors.success
                        probe?.result is EnhancedReadResult.Incomplete -> colors.warning
                        else -> colors.secondaryText
                    },
                    fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                probe?.let { Text("Leído a las ${TimeFormat.timeWithSeconds(it.atMs)}", fontSize = 13.sp, color = colors.secondaryText) }
            }
            CivicButton(if (probe == null) "Consultar" else "Repetir", onClick = { viewModel.probeDid(did) }, icon = Icons.Outlined.Sync, enabled = canInteract, outlined = probe != null)
        }
    }
}

private fun formatSignal(value: Double, decimals: Int): String =
    if (decimals == 0) "%,d".format(value.toLong()) else "%.${decimals}f".format(value)

private fun shortDescribe(result: EnhancedReadResult): String = when (result) {
    is EnhancedReadResult.Value -> "responde"
    is EnhancedReadResult.Incomplete -> "incompleta"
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CivicCard(Modifier.weight(1f)) {
            SectionTitle("Tu escáner")
            Spacer(Modifier.height(8.dp))
            MetricTile("Versión que reporta", ui.adapter?.version ?: UnitFormatter.NOT_AVAILABLE, icon = Icons.Outlined.Memory)
            Spacer(Modifier.height(10.dp))
            MetricTile("Protocolo con el auto", ui.adapter?.protocol ?: UnitFormatter.NOT_AVAILABLE, icon = Icons.Outlined.Cable)
            Spacer(Modifier.height(10.dp))
            Text(
                "La versión es lo que dice el chip; los clones baratos a veces dicen v1.5 aunque sean otra cosa. Lo que importa es la prueba de velocidad.",
                style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText,
            )
        }
        CivicCard(Modifier.weight(1.4f)) {
            SectionTitle("Prueba de velocidad") {
                val running = ui.benchmarkProgress != null
                if (running) CivicButton("Detener", onClick = viewModel::stopBenchmark, icon = Icons.Outlined.Stop, outlined = true)
                else CivicButton("Medir 20 s", onClick = viewModel::runBenchmark, icon = Icons.Outlined.Speed, enabled = canInteract)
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
        "Respuesta incompleta: llegaron ${result.received} de ${result.expected} bytes (${result.hex}). Prueba con «Motor y transmisión (7E0)»."
    is EnhancedReadResult.Negative -> result.description
    EnhancedReadResult.NoResponse -> "Sin respuesta (N/D)"
    is EnhancedReadResult.Failure -> result.message
}
