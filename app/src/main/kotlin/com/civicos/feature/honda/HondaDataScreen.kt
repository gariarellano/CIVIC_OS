package com.civicos.feature.honda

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
import androidx.compose.material.icons.outlined.Info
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
import com.civicos.vehicle.obd.EnhancedPid
import com.civicos.vehicle.obd.EnhancedReadResult

@Composable
fun HondaDataScreen(state: VehicleUiState, viewModel: HondaDataViewModel = hiltViewModel()) {
    val colors = CivicTheme.colors
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val realConnected = state.snapshot.source.isReal && state.connection.isConnected
    val canInteract = realConnected && !state.isMovingWithRealData

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InfoBanner(
            "Modo experimental de sólo lectura. Consulta datos propios de Honda que no forman parte del OBD2 estándar. " +
                "Si tu Civic no responde, se muestra N/D. Nunca se escribe nada en la computadora del auto.",
            colors.accent, Icons.Outlined.Info,
        )
        if (!realConnected) {
            InfoBanner(
                "Disponible sólo con el adaptador OBD2 conectado. Con el simulador no se muestran datos Honda para no presentar valores inventados.",
                colors.warning, Icons.Outlined.WarningAmber,
            )
        } else if (state.isMovingWithRealData) {
            InfoBanner("Por seguridad, las consultas manuales se desactivan con el auto en movimiento. La lectura continua sigue activa.", colors.warning, Icons.Outlined.WarningAmber)
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Computadora a consultar")
            Spacer(Modifier.height(8.dp))
            OptionSelector(
                options = EcuTarget.entries, selected = ui.target, label = { it.label },
                onSelect = viewModel::setTarget, enabled = canInteract && !ui.scanning,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        viewModel.candidates.forEach { pid ->
            CandidateCard(pid, ui, state, canInteract, viewModel)
        }

        CivicCard(Modifier.fillMaxWidth()) {
            SectionTitle("Marcha actual y vida del aceite")
            Spacer(Modifier.height(6.dp))
            Text(
                "No encontré un identificador público confirmado para el Civic 2012–2015. Por eso se muestran como N/D. " +
                    "Con el escáner de abajo puedes buscar qué identificadores responde tu auto; si alguno coincide con la marcha o la vida del aceite, se puede agregar.",
                style = MaterialTheme.typography.bodyLarge, color = colors.secondaryText,
            )
        }

        ScannerCard(ui, canInteract, viewModel)
    }
}

@Composable
private fun CandidateCard(pid: EnhancedPid, ui: HondaDataUiState, state: VehicleUiState, canInteract: Boolean, viewModel: HondaDataViewModel) {
    val colors = CivicTheme.colors
    val probe = ui.results[pid.id]
    val result = probe?.result
    val decoded = (result as? EnhancedReadResult.Value)?.let { pid.decode(it.data) }
    CivicCard(Modifier.fillMaxWidth()) {
        SectionTitle(pid.label)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricTile(
                "Valor", if (pid.unit == "°C") UnitFormatter.temperature(decoded, state.preferences.units.temperature) else UnitFormatter.decimal(decoded, 1, " ${pid.unit}"),
                modifier = Modifier.width(220.dp),
                valueColor = if (decoded == null) colors.secondaryText else colors.text,
            )
            Column(Modifier.weight(1f)) {
                Text("Comando ${pid.command} · fórmula ${pid.formula}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                Text(describe(result), style = MaterialTheme.typography.bodyLarge, color = if (result is EnhancedReadResult.Value) colors.success else colors.text)
                probe?.let { Text("Leído a las ${TimeFormat.timeWithSeconds(it.atMs)}", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText) }
            }
            CivicButton("Leer", onClick = { viewModel.read(pid) }, icon = Icons.Outlined.Sync, enabled = canInteract)
        }
        SwitchRow(
            "Leer cada 2 segundos", pid.id in ui.liveIds, { viewModel.setLive(pid, it) },
            subtitle = "Se apaga sola si el auto no responde", enabled = canInteract || pid.id in ui.liveIds,
        )
        Text(pid.sourceNote, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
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

private fun describe(result: EnhancedReadResult?): String = when (result) {
    null -> "Sin consultar"
    is EnhancedReadResult.Value -> "Responde: ${result.hex}"
    is EnhancedReadResult.Negative -> result.description
    EnhancedReadResult.NoResponse -> "Sin respuesta (N/D)"
    is EnhancedReadResult.Failure -> result.message
}
